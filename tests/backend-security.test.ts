import assert from 'node:assert/strict';
import http from 'node:http';
import { afterEach, describe, it } from 'node:test';
import { signJwt } from '../backend/src/jwt.ts';
import { createAppServer } from '../backend/src/server.ts';
import { BudgetStore } from '../backend/src/store.ts';

const TEST_SECRET = 'test-qa-security-secret-2026';

interface TestContext {
  server: http.Server;
  baseUrl: string;
  store: BudgetStore;
  setNow: (iso: string) => void;
}

async function startTestServer(initialIso = '2026-12-04T12:00:00Z'): Promise<TestContext> {
  let currentNow = new Date(initialIso);
  const store = new BudgetStore(() => currentNow);
  const server = createAppServer({ store, jwtSecret: TEST_SECRET });
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
  const addr = server.address();
  if (!addr || typeof addr === 'string') throw new Error('Unexpected server address');
  return {
    server,
    baseUrl: `http://127.0.0.1:${addr.port}`,
    store,
    setNow: (iso: string) => {
      currentNow = new Date(iso);
    },
  };
}

function makeToken(sub: string, name = sub, expOffsetSec = 3600): string {
  const nowSec = Math.floor(Date.now() / 1000);
  return signJwt({ sub, name, iat: nowSec, exp: nowSec + expOffsetSec }, TEST_SECRET);
}

async function api(
  baseUrl: string,
  method: string,
  path: string,
  token?: string,
  body?: unknown,
): Promise<{ status: number; data: any }> {
  const headers: Record<string, string> = {};
  if (token) headers.authorization = `Bearer ${token}`;
  if (body !== undefined) headers['content-type'] = 'application/json';

  const res = await fetch(`${baseUrl}${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  return { status: res.status, data: text ? JSON.parse(text) : null };
}

describe('Backend Security & QA Review', () => {
  const servers: http.Server[] = [];

  afterEach(async () => {
    while (servers.length > 0) {
      const s = servers.pop()!;
      await new Promise<void>((resolve) => s.close(() => resolve()));
    }
  });

  it('prevents replay / duplicate event_id across concurrent batches', async () => {
    const ctx = await startTestServer();
    servers.push(ctx.server);

    const aliceToken = makeToken('alice', 'Alice');
    const bobToken = makeToken('bob', 'Bob');

    const created = await api(ctx.baseUrl, 'POST', '/v1/groups', aliceToken, {
      name: 'Crew',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 600,
      share_usage_consent: true,
    });
    assert.equal(created.status, 201);
    const { group_id: groupId, invite_code: inviteCode } = created.data;

    const joined = await api(ctx.baseUrl, 'POST', '/v1/groups/join', bobToken, {
      invite_code: inviteCode,
      share_usage_consent: true,
    });
    assert.equal(joined.status, 200);

    const sharedEventId = '11111111-1111-4111-8111-111111111111';
    const payload = {
      events: [
        {
          event_id: sharedEventId,
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:00:00Z',
          duration_seconds: 45,
          is_offline_reconciliation: false,
        },
      ],
    };

    const responses = await Promise.all(
      Array.from({ length: 8 }, (_, i) =>
        api(ctx.baseUrl, 'POST', '/v1/usage-events', i % 2 === 0 ? aliceToken : bobToken, payload),
      ),
    );

    let acceptedCount = 0;
    let duplicateCount = 0;
    for (const r of responses) {
      assert.equal(r.status, 200);
      acceptedCount += r.data.accepted_event_ids.length;
      duplicateCount += r.data.duplicate_event_ids.length;
    }
    assert.equal(acceptedCount, 1);
    assert.equal(duplicateCount, 7);

    const state = await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, aliceToken);
    assert.equal(state.status, 200);
    assert.equal(state.data.consumed_seconds, 45);
    assert.equal(state.data.remaining_seconds, 555);
  });

  it('rejects tampered JWT, alg=none JWT, expired JWT, forged member_id, and cross-group access', async () => {
    const ctx = await startTestServer();
    servers.push(ctx.server);

    const aliceToken = makeToken('alice', 'Alice');
    const bobToken = makeToken('bob', 'Bob');
    const malloryToken = makeToken('mallory', 'Mallory');

    const created = await api(ctx.baseUrl, 'POST', '/v1/groups', aliceToken, {
      name: 'Private Group',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 300,
      share_usage_consent: true,
    });
    const { group_id: groupId, invite_code: inviteCode } = created.data;

    const bobJoined = await api(ctx.baseUrl, 'POST', '/v1/groups/join', bobToken, {
      invite_code: inviteCode,
      share_usage_consent: true,
    });
    const bobMemberId = bobJoined.data.member_id;

    // 1. Tampered signature
    const parts = aliceToken.split('.');
    const tampered = `${parts[0]}.${parts[1]}.tamperedSignature`;
    assert.equal((await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, tampered)).status, 401);

    // 2. alg=none bypass attempt
    const noneHeader = Buffer.from(JSON.stringify({ alg: 'none', typ: 'JWT' })).toString('base64url');
    const noneBody = Buffer.from(JSON.stringify({ sub: 'alice', exp: 9999999999 })).toString('base64url');
    assert.equal((await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, `${noneHeader}.${noneBody}.`)).status, 401);

    // 3. Expired JWT
    const expired = makeToken('alice', 'Alice', -10);
    assert.equal((await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, expired)).status, 401);

    // 4. Cross-group unauthorized access by non-member Mallory
    assert.equal((await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, malloryToken)).status, 403);
    assert.equal(
      (
        await api(ctx.baseUrl, 'POST', `/v1/groups/${groupId}/health`, malloryToken, {
          tracking_health: 'ACTIVE',
        })
      ).status,
      403,
    );
    assert.equal(
      (
        await api(ctx.baseUrl, 'PATCH', `/v1/groups/${groupId}/timezone`, malloryToken, {
          iana_timezone: 'America/New_York',
        })
      ).status,
      403,
    );
    assert.equal(
      (
        await api(ctx.baseUrl, 'POST', '/v1/usage-events', malloryToken, {
          events: [
            {
              event_id: '22222222-2222-4222-8222-222222222222',
              group_id: groupId,
              member_id: bobMemberId,
              app_id: 'com.instagram.android',
              started_at: '2026-12-04T12:00:00Z',
              duration_seconds: 30,
            },
          ],
        })
      ).status,
      403,
    );

    // 5. Forged member_id inside payload by Alice must still attribute to Alice, not Bob
    const forgedRes = await api(ctx.baseUrl, 'POST', '/v1/usage-events', aliceToken, {
      events: [
        {
          event_id: '33333333-3333-4333-8333-333333333333',
          group_id: groupId,
          member_id: bobMemberId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:00:00Z',
          duration_seconds: 25,
        },
      ],
    });
    assert.equal(forgedRes.status, 200);
    assert.deepEqual(forgedRes.data.accepted_event_ids, ['33333333-3333-4333-8333-333333333333']);

    const state = await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, aliceToken);
    const bobState = state.data.members.find((m: any) => m.member_id === bobMemberId);
    const aliceState = state.data.members.find((m: any) => m.member_id !== bobMemberId);
    assert.equal(bobState.consumed_seconds, 0);
    assert.equal(aliceState.consumed_seconds, 25);
  });

  it('enforces clock skew bounds (>60s future, >7d past) and duration bounds (0, 301, -5, 1, 300)', async () => {
    const ctx = await startTestServer('2026-12-04T12:00:00Z');
    servers.push(ctx.server);

    const aliceToken = makeToken('alice', 'Alice');
    const created = await api(ctx.baseUrl, 'POST', '/v1/groups', aliceToken, {
      name: 'Bounds',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 1000,
      share_usage_consent: true,
    });
    const groupId = created.data.group_id;

    const res = await api(ctx.baseUrl, 'POST', '/v1/usage-events', aliceToken, {
      events: [
        // Excessive future skew (+61s)
        {
          event_id: 'e-future-61',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:01:01Z',
          duration_seconds: 30,
        },
        // Acceptable minor future skew (+30s) -> clamped to now
        {
          event_id: 'e-future-30',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:00:30Z',
          duration_seconds: 1,
        },
        // Too old (>7d past)
        {
          event_id: 'e-old-8d',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-11-26T11:59:59Z',
          duration_seconds: 30,
        },
        // Boundary durations: 0, 301, -5 (invalid), 300 (valid)
        {
          event_id: 'e-dur-0',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:00:00Z',
          duration_seconds: 0,
        },
        {
          event_id: 'e-dur-301',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:00:00Z',
          duration_seconds: 301,
        },
        {
          event_id: 'e-dur-neg5',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:00:00Z',
          duration_seconds: -5,
        },
        {
          event_id: 'e-dur-300',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:00:00Z',
          duration_seconds: 300,
        },
      ],
    });

    assert.equal(res.status, 200);
    assert.deepEqual(res.data.accepted_event_ids, ['e-future-30', 'e-dur-300']);
    assert.deepEqual(res.data.rejected_events, [
      { event_id: 'e-future-61', reason: 'CLOCK_SKEW_TOO_FAR_FUTURE' },
      { event_id: 'e-old-8d', reason: 'EVENT_TOO_OLD' },
      { event_id: 'e-dur-0', reason: 'INVALID_DURATION' },
      { event_id: 'e-dur-301', reason: 'INVALID_DURATION' },
      { event_id: 'e-dur-neg5', reason: 'INVALID_DURATION' },
    ]);
    assert.equal(res.data.group_state.consumed_seconds, 301);
  });

  it('prevents malicious admin timezone flip from resetting current period early and blocks non-admin', async () => {
    const ctx = await startTestServer('2026-12-04T20:00:00Z');
    servers.push(ctx.server);

    const adminToken = makeToken('admin', 'Admin');
    const memberToken = makeToken('member', 'Member');

    const created = await api(ctx.baseUrl, 'POST', '/v1/groups', adminToken, {
      name: 'TZ Test',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 100,
      share_usage_consent: true,
    });
    const { group_id: groupId, invite_code: inviteCode } = created.data;
    await api(ctx.baseUrl, 'POST', '/v1/groups/join', memberToken, {
      invite_code: inviteCode,
      share_usage_consent: true,
    });

    // Exhaust pool in UTC on 2026-12-04
    const exhaust = await api(ctx.baseUrl, 'POST', '/v1/usage-events', adminToken, {
      events: [
        {
          event_id: 'tz-exhaust-1',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T20:00:00Z',
          duration_seconds: 100,
        },
      ],
    });
    assert.equal(exhaust.data.group_state.is_exhausted, true);
    assert.equal(exhaust.data.group_state.remaining_seconds, 0);

    // Non-admin must fail 403
    const nonAdminPatch = await api(ctx.baseUrl, 'PATCH', `/v1/groups/${groupId}/timezone`, memberToken, {
      iana_timezone: 'Pacific/Kiritimati',
    });
    assert.equal(nonAdminPatch.status, 403);

    // Admin flips timezone to UTC+14 (where it is already 2026-12-05 10:00)
    const adminPatch = await api(ctx.baseUrl, 'PATCH', `/v1/groups/${groupId}/timezone`, adminToken, {
      iana_timezone: 'Pacific/Kiritimati',
    });
    assert.equal(adminPatch.status, 200);
    assert.equal(adminPatch.data.active_timezone, 'UTC');
    assert.equal(adminPatch.data.pending_timezone, 'Pacific/Kiritimati');

    // Current period MUST remain exhausted on 2026-12-04 UTC
    const stateBeforeReset = await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, adminToken);
    assert.equal(stateBeforeReset.data.iana_timezone, 'UTC');
    assert.equal(stateBeforeReset.data.period_date, '2026-12-04');
    assert.equal(stateBeforeReset.data.is_exhausted, true);
    assert.equal(stateBeforeReset.data.remaining_seconds, 0);

    // Advance past UTC midnight -> pending timezone takes effect on next boundary
    ctx.setNow('2026-12-05T00:01:00Z');
    const stateAfterReset = await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, adminToken);
    assert.equal(stateAfterReset.data.iana_timezone, 'Pacific/Kiritimati');
    assert.equal(stateAfterReset.data.period_date, '2026-12-05');
    assert.equal(stateAfterReset.data.is_exhausted, false);
    assert.equal(stateAfterReset.data.remaining_seconds, 100);
  });

  it('rejects usage events from a member who left after left_at', async () => {
    const ctx = await startTestServer('2026-12-04T12:00:00Z');
    servers.push(ctx.server);

    const adminToken = makeToken('admin', 'Admin');
    const leaverToken = makeToken('leaver', 'Leaver');

    const created = await api(ctx.baseUrl, 'POST', '/v1/groups', adminToken, {
      name: 'Leave Test',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 300,
      share_usage_consent: true,
    });
    const { group_id: groupId, invite_code: inviteCode } = created.data;

    await api(ctx.baseUrl, 'POST', '/v1/groups/join', leaverToken, {
      invite_code: inviteCode,
      share_usage_consent: true,
    });

    ctx.setNow('2026-12-04T12:10:00Z');
    await ctx.store.leaveGroup({ userId: 'leaver', displayName: 'Leaver' }, groupId);

    // GET state and POST health must return 403 for left member
    assert.equal((await api(ctx.baseUrl, 'GET', `/v1/groups/${groupId}/state`, leaverToken)).status, 403);
    assert.equal(
      (
        await api(ctx.baseUrl, 'POST', `/v1/groups/${groupId}/health`, leaverToken, {
          tracking_health: 'ACTIVE',
        })
      ).status,
      403,
    );

    // Left member calling POST /v1/usage-events must fail with 403 Forbidden
    ctx.setNow('2026-12-04T12:15:00Z');
    const postLeftRes = await api(ctx.baseUrl, 'POST', '/v1/usage-events', leaverToken, {
      events: [
        {
          event_id: 'after-leave-1',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:12:00Z',
          duration_seconds: 30,
        },
      ],
    });
    assert.equal(postLeftRes.status, 403);
  });

  it('reconciles offline usage into negative remaining_seconds debt', async () => {
    const ctx = await startTestServer('2026-12-04T12:00:00Z');
    servers.push(ctx.server);

    const aliceToken = makeToken('alice', 'Alice');
    const created = await api(ctx.baseUrl, 'POST', '/v1/groups', aliceToken, {
      name: 'Debt Test',
      iana_timezone: 'UTC',
      daily_allowance_seconds: 100,
      share_usage_consent: true,
    });
    const groupId = created.data.group_id;

    ctx.setNow('2026-12-04T12:10:00Z');
    const res = await api(ctx.baseUrl, 'POST', '/v1/usage-events', aliceToken, {
      events: [
        {
          event_id: 'offline-debt-1',
          group_id: groupId,
          app_id: 'com.instagram.android',
          started_at: '2026-12-04T12:05:00Z',
          duration_seconds: 180,
          is_offline_reconciliation: true,
        },
      ],
    });
    assert.equal(res.status, 200);
    assert.equal(res.data.group_state.consumed_seconds, 180);
    assert.equal(res.data.group_state.remaining_seconds, -80);
    assert.equal(res.data.group_state.is_exhausted, true);
  });

  it('rejects JWT without exp, rejects non-object JSON with 400, and throws if JWT_SECRET is missing', async () => {
    const prevSecret = process.env.JWT_SECRET;
    delete process.env.JWT_SECRET;
    try {
      assert.throws(() => createAppServer({ store: new BudgetStore() }));
    } finally {
      if (prevSecret !== undefined) process.env.JWT_SECRET = prevSecret;
    }

    const ctx = await startTestServer('2026-12-04T12:00:00Z');
    servers.push(ctx.server);

    // JWT without exp must be rejected (401)
    const noExpToken = signJwt({ sub: 'alice', name: 'Alice' }, TEST_SECRET);
    assert.equal((await api(ctx.baseUrl, 'POST', '/v1/groups', noExpToken, {})).status, 401);

    const aliceToken = makeToken('alice', 'Alice');
    // Non-object JSON body (null) must return 400, not 500
    assert.equal((await api(ctx.baseUrl, 'POST', '/v1/groups', aliceToken, null)).status, 400);
  });
});
