import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { BudgetStore, HttpError } from '../src/store.ts';
import type { AuthUser, GroupStateResponse } from '../src/types.ts';

function makeClock(initialIso: string) {
  let current = new Date(initialIso).getTime();
  return {
    now: () => new Date(current),
    advanceMs: (ms: number) => {
      current += ms;
    },
    setIso: (iso: string) => {
      current = new Date(iso).getTime();
    },
  };
}

const alice: AuthUser = { userId: 'user-alice', displayName: 'Alice' };
const bob: AuthUser = { userId: 'user-bob', displayName: 'Bob' };
const charlie: AuthUser = { userId: 'user-charlie', displayName: 'Charlie' };

describe('BudgetStore', () => {
  it('handles concurrent usage events from multiple members without lost updates', async () => {
    const clock = makeClock('2026-12-04T10:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'Weekend Crew',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 1000,
      share_usage_consent: true,
    });
    await store.joinGroup(bob, {
      invite_code: created.invite_code,
      share_usage_consent: true,
    });

    const aliceEvents = Array.from({ length: 10 }, () => ({
      event_id: crypto.randomUUID(),
      group_id: created.group_id,
      app_id: 'com.instagram.android',
      started_at: '2026-12-04T10:00:00Z',
      duration_seconds: 30,
      is_offline_reconciliation: false,
    }));
    const bobEvents = Array.from({ length: 10 }, () => ({
      event_id: crypto.randomUUID(),
      group_id: created.group_id,
      app_id: 'com.instagram.android',
      started_at: '2026-12-04T10:00:00Z',
      duration_seconds: 25,
      is_offline_reconciliation: false,
    }));

    await Promise.all([
      ...aliceEvents.map((e) => store.ingestUsageEvents(alice, [e])),
      ...bobEvents.map((e) => store.ingestUsageEvents(bob, [e])),
    ]);

    const state = await store.getGroupState(alice, created.group_id);
    assert.equal(state.consumed_seconds, 550);
    assert.equal(state.remaining_seconds, 450);
    assert.equal(state.is_exhausted, false);
  });

  it('deduplicates repeated event_id across requests and within a batch', async () => {
    const clock = makeClock('2026-12-04T10:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'Test',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 600,
      share_usage_consent: true,
    });

    const eventId = crypto.randomUUID();
    const ev = {
      event_id: eventId,
      group_id: created.group_id,
      app_id: 'com.instagram.android',
      started_at: '2026-12-04T10:00:00Z',
      duration_seconds: 60,
    };

    const first = await store.ingestUsageEvents(alice, [ev, ev]);
    assert.deepEqual(first.accepted_event_ids, [eventId]);
    assert.deepEqual(first.duplicate_event_ids, [eventId]);
    assert.equal(first.group_state.consumed_seconds, 60);

    const second = await store.ingestUsageEvents(alice, [ev]);
    assert.deepEqual(second.accepted_event_ids, []);
    assert.deepEqual(second.duplicate_event_ids, [eventId]);
    assert.equal(second.group_state.consumed_seconds, 60);
  });

  it('allows negative debt balance on offline reconciliation', async () => {
    const clock = makeClock('2026-12-04T09:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'Debt Test',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 100,
      share_usage_consent: true,
    });

    clock.setIso('2026-12-04T10:00:00Z');
    const res = await store.ingestUsageEvents(alice, [
      {
        event_id: crypto.randomUUID(),
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T09:50:00Z',
        duration_seconds: 150,
        is_offline_reconciliation: true,
      },
    ]);

    assert.equal(res.accepted_event_ids.length, 1);
    assert.equal(res.group_state.consumed_seconds, 150);
    assert.equal(res.group_state.remaining_seconds, -50);
    assert.equal(res.group_state.is_exhausted, true);
  });

  it('rejects wrong app_id, invalid duration, and excessive future clock skew, while clamping minor skew', async () => {
    const clock = makeClock('2026-12-04T10:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'Validation',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 1000,
      share_usage_consent: true,
    });

    const wrongAppId = crypto.randomUUID();
    const zeroDurId = crypto.randomUUID();
    const overDurId = crypto.randomUUID();
    const farFutureId = crypto.randomUUID();
    const minorSkewId = crypto.randomUUID();

    const res = await store.ingestUsageEvents(alice, [
      {
        event_id: wrongAppId,
        group_id: created.group_id,
        app_id: 'com.tiktok.android',
        started_at: '2026-12-04T10:00:00Z',
        duration_seconds: 30,
      },
      {
        event_id: zeroDurId,
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T10:00:00Z',
        duration_seconds: 0,
      },
      {
        event_id: overDurId,
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T10:00:00Z',
        duration_seconds: 301,
      },
      {
        event_id: farFutureId,
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T10:05:00Z',
        duration_seconds: 30,
      },
      {
        event_id: minorSkewId,
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T10:00:20Z',
        duration_seconds: 30,
      },
    ]);

    assert.deepEqual(res.accepted_event_ids, [minorSkewId]);
    assert.equal(res.rejected_events.length, 4);
    assert.deepEqual(
      res.rejected_events.map((r) => r.event_id),
      [wrongAppId, zeroDurId, overDurId, farFutureId],
    );
    assert.equal(res.group_state.consumed_seconds, 30);
  });

  it('enforces membership joined_at and left_at boundaries while preserving historical usage', async () => {
    const clock = makeClock('2026-12-04T10:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'Membership',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 1000,
      share_usage_consent: true,
    });

    clock.setIso('2026-12-04T11:00:00Z');
    await store.joinGroup(bob, {
      invite_code: created.invite_code,
      share_usage_consent: true,
    });

    clock.setIso('2026-12-04T11:10:00Z');
    const beforeJoinId = crypto.randomUUID();
    const validId = crypto.randomUUID();
    const res1 = await store.ingestUsageEvents(bob, [
      {
        event_id: beforeJoinId,
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T10:30:00Z',
        duration_seconds: 30,
      },
      {
        event_id: validId,
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T11:05:00Z',
        duration_seconds: 45,
      },
    ]);

    assert.deepEqual(res1.accepted_event_ids, [validId]);
    assert.equal(res1.rejected_events[0].event_id, beforeJoinId);
    assert.equal(res1.rejected_events[0].reason, 'OUTSIDE_MEMBERSHIP_WINDOW');

    clock.setIso('2026-12-04T12:00:00Z');
    await store.leaveGroup(bob, created.group_id);

    clock.setIso('2026-12-04T12:30:00Z');
    const afterLeaveId = crypto.randomUUID();
    await assert.rejects(
      () =>
        store.ingestUsageEvents(bob, [
          {
            event_id: afterLeaveId,
            group_id: created.group_id,
            app_id: 'com.instagram.android',
            started_at: '2026-12-04T12:10:00Z',
            duration_seconds: 30,
          },
        ]),
      (err: unknown) => err instanceof HttpError && err.status === 403,
    );

    // Historical usage remains with the group.
    const state = await store.getGroupState(alice, created.group_id);
    assert.equal(state.consumed_seconds, 45);
  });

  it('resets daily budget at group timezone boundary and activates pending_timezone on next reset', async () => {
    // 2026-12-04T18:00:00Z is 2026-12-04 23:30 IST in Asia/Kolkata (+05:30)
    const clock = makeClock('2026-12-04T18:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'IST Crew',
      iana_timezone: 'Asia/Kolkata',
      daily_allowance_seconds: 600,
      share_usage_consent: true,
    });
    assert.equal(created.period_date, '2026-12-04');

    await store.ingestUsageEvents(alice, [
      {
        event_id: crypto.randomUUID(),
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T18:00:00Z',
        duration_seconds: 120,
      },
    ]);

    // Admin schedules timezone change to UTC for next daily reset boundary.
    const tzRes = await store.scheduleTimezoneChange(alice, created.group_id, 'UTC');
    assert.equal(tzRes.active_timezone, 'Asia/Kolkata');
    assert.equal(tzRes.pending_timezone, 'UTC');

    // Still 2026-12-04 in Asia/Kolkata at 18:20Z (23:50 IST): old timezone and consumed_seconds remain.
    clock.setIso('2026-12-04T18:20:00Z');
    const beforeReset = await store.getGroupState(alice, created.group_id);
    assert.equal(beforeReset.iana_timezone, 'Asia/Kolkata');
    assert.equal(beforeReset.period_date, '2026-12-04');
    assert.equal(beforeReset.consumed_seconds, 120);

    // Cross midnight IST (18:35Z = 2026-12-05 00:05 IST): pending_timezone 'UTC' activates!
    // In UTC at 18:35Z, the date is 2026-12-04 (wait: 2026-12-04T18:35Z in UTC is 2026-12-04,
    // or at 2026-12-05T00:05Z it is 2026-12-05). Let's test at 2026-12-05T00:05:00Z.
    clock.setIso('2026-12-05T00:05:00Z');
    const afterReset = await store.getGroupState(alice, created.group_id);
    assert.equal(afterReset.iana_timezone, 'UTC');
    assert.equal(afterReset.period_date, '2026-12-05');
    assert.equal(afterReset.consumed_seconds, 0);
    assert.equal(afterReset.remaining_seconds, 600);
    assert.equal(afterReset.resets_at_utc, '2026-12-06T00:00:00Z');
  });

  it('rejects unauthorized group access and non-admin timezone changes with 403', async () => {
    const clock = makeClock('2026-12-04T10:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'Private',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 600,
      share_usage_consent: true,
    });
    await store.joinGroup(bob, {
      invite_code: created.invite_code,
      share_usage_consent: true,
    });

    await assert.rejects(
      () => store.getGroupState(charlie, created.group_id),
      (err: unknown) => err instanceof HttpError && err.status === 403,
    );

    await assert.rejects(
      () => store.scheduleTimezoneChange(bob, created.group_id, 'America/New_York'),
      (err: unknown) => err instanceof HttpError && err.status === 403,
    );
  });

  it('emits group_state_updated on usage ingestion and health updates', async () => {
    const clock = makeClock('2026-12-04T10:00:00Z');
    const store = new BudgetStore(clock.now);

    const created = await store.createGroup(alice, {
      name: 'Events',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 600,
      share_usage_consent: true,
    });

    const updates: GroupStateResponse[] = [];
    store.events.on('group_state_updated', (payload: GroupStateResponse) => {
      updates.push(payload);
    });

    await store.ingestUsageEvents(alice, [
      {
        event_id: crypto.randomUUID(),
        group_id: created.group_id,
        app_id: 'com.instagram.android',
        started_at: '2026-12-04T10:00:00Z',
        duration_seconds: 30,
      },
    ]);
    await store.reportHealth(alice, created.group_id, 'PERMISSION_REVOKED');

    assert.equal(updates.length, 2);
    assert.equal(updates[0].consumed_seconds, 30);
    assert.equal(updates[1].members[0].tracking_health, 'PERMISSION_REVOKED');
  });
});
