import { describe, it, beforeEach, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import type { Server } from 'node:http';
import { createAppServer } from '../src/server.ts';
import { BudgetStore } from '../src/store.ts';
import { signJwt } from '../src/jwt.ts';

const JWT_SECRET = 'integration-test-secret';

function makeToken(sub: string, name: string): string {
  return signJwt(
    { sub, name, exp: Math.floor(Date.now() / 1000) + 3600 },
    JWT_SECRET,
  );
}

describe('HTTP API integration', () => {
  let server: Server;
  let baseUrl: string;
  let nowMs: number;

  beforeEach(async () => {
    nowMs = Date.parse('2026-12-04T12:00:00Z');
    const store = new BudgetStore(() => new Date(nowMs));
    server = createAppServer({ store, jwtSecret: JWT_SECRET });
    await new Promise<void>((resolve) => {
      server.listen(0, '127.0.0.1', () => resolve());
    });
    const addr = server.address() as { port: number };
    baseUrl = `http://127.0.0.1:${addr.port}`;
  });

  afterEach(async () => {
    await new Promise<void>((resolve, reject) => {
      server.close((err) => (err ? reject(err) : resolve()));
    });
  });

  it('returns 401 when Authorization header is missing or invalid', async () => {
    const res1 = await fetch(`${baseUrl}/v1/groups`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({}),
    });
    assert.equal(res1.status, 401);

    const res2 = await fetch(`${baseUrl}/v1/groups`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: 'Bearer bad.token.here',
      },
      body: JSON.stringify({}),
    });
    assert.equal(res2.status, 401);
  });

  it('throws on startup if no JWT secret is provided and returns 400 on malformed/non-object JSON', async () => {
    const prevSecret = process.env.JWT_SECRET;
    delete process.env.JWT_SECRET;
    try {
      assert.throws(() => createAppServer({ store: new BudgetStore() }), /JWT_SECRET/);
    } finally {
      if (prevSecret !== undefined) process.env.JWT_SECRET = prevSecret;
    }

    const token = makeToken('user-alice', 'Alice');
    const badJson = await fetch(`${baseUrl}/v1/groups`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${token}`,
      },
      body: '{not-valid-json',
    });
    assert.equal(badJson.status, 400);

    const nonObject = await fetch(`${baseUrl}/v1/groups`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${token}`,
      },
      body: '["array-not-object"]',
    });
    assert.equal(nonObject.status, 400);
  });

  it('supports full group lifecycle, concurrent usage events, health, timezone, and 403 enforcement', async () => {
    const aliceToken = makeToken('user-alice', 'Alice');
    const bobToken = makeToken('user-bob', 'Bob');
    const charlieToken = makeToken('user-charlie', 'Charlie');

    // 1. Create group
    const createRes = await fetch(`${baseUrl}/v1/groups`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${aliceToken}`,
      },
      body: JSON.stringify({
        name: 'Weekend Crew',
        iana_timezone: 'Asia/Kolkata',
        daily_allowance_seconds: 10800,
        share_usage_consent: true,
      }),
    });
    assert.equal(createRes.status, 201);
    const created = (await createRes.json()) as {
      group_id: string;
      invite_code: string;
      period_date: string;
      remaining_seconds: number;
    };
    assert.equal(created.period_date, '2026-12-04');
    assert.equal(created.remaining_seconds, 10800);

    // 2. Bob joins group
    const joinRes = await fetch(`${baseUrl}/v1/groups/join`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${bobToken}`,
      },
      body: JSON.stringify({
        invite_code: created.invite_code,
        share_usage_consent: true,
      }),
    });
    assert.equal(joinRes.status, 200);
    const joined = (await joinRes.json()) as {
      group_id: string;
      member_id: string;
      joined_at: string;
    };
    assert.equal(joined.group_id, created.group_id);

    // 3. Concurrent usage events from Alice and Bob + duplicate event_id
    const sharedEventId = crypto.randomUUID();
    const bobEventId = crypto.randomUUID();
    const [u1, u2, u3] = await Promise.all([
      fetch(`${baseUrl}/v1/usage-events`, {
        method: 'POST',
        headers: {
          'content-type': 'application/json',
          authorization: `Bearer ${aliceToken}`,
        },
        body: JSON.stringify({
          events: [
            {
              event_id: sharedEventId,
              group_id: created.group_id,
              app_id: 'com.instagram.android',
              started_at: '2026-12-04T12:00:00Z',
              duration_seconds: 30,
              is_offline_reconciliation: false,
            },
          ],
        }),
      }),
      fetch(`${baseUrl}/v1/usage-events`, {
        method: 'POST',
        headers: {
          'content-type': 'application/json',
          authorization: `Bearer ${aliceToken}`,
        },
        body: JSON.stringify({
          events: [
            {
              event_id: sharedEventId,
              group_id: created.group_id,
              app_id: 'com.instagram.android',
              started_at: '2026-12-04T12:00:00Z',
              duration_seconds: 30,
              is_offline_reconciliation: false,
            },
          ],
        }),
      }),
      fetch(`${baseUrl}/v1/usage-events`, {
        method: 'POST',
        headers: {
          'content-type': 'application/json',
          authorization: `Bearer ${bobToken}`,
        },
        body: JSON.stringify({
          events: [
            {
              event_id: bobEventId,
              group_id: created.group_id,
              app_id: 'com.instagram.android',
              started_at: '2026-12-04T12:00:00Z',
              duration_seconds: 60,
              is_offline_reconciliation: false,
            },
          ],
        }),
      }),
    ]);

    assert.equal(u1.status, 200);
    assert.equal(u2.status, 200);
    assert.equal(u3.status, 200);

    // 4. Health update
    const healthRes = await fetch(`${baseUrl}/v1/groups/${created.group_id}/health`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${bobToken}`,
      },
      body: JSON.stringify({ tracking_health: 'DELAYED' }),
    });
    assert.equal(healthRes.status, 204);

    // 5. Get authoritative group state
    const stateRes = await fetch(`${baseUrl}/v1/groups/${created.group_id}/state`, {
      headers: { authorization: `Bearer ${aliceToken}` },
    });
    assert.equal(stateRes.status, 200);
    const state = (await stateRes.json()) as {
      consumed_seconds: number;
      remaining_seconds: number;
      resets_at_utc: string;
      members: Array<{ display_name: string; consumed_seconds: number; tracking_health: string }>;
    };
    assert.equal(state.consumed_seconds, 90);
    assert.equal(state.remaining_seconds, 10710);
    assert.equal(state.resets_at_utc, '2026-12-04T18:30:00Z');
    const bobState = state.members.find((m) => m.display_name === 'Bob');
    assert.equal(bobState?.consumed_seconds, 60);
    assert.equal(bobState?.tracking_health, 'DELAYED');

    // 6. Unauthorized non-member access -> 403
    const unauthState = await fetch(`${baseUrl}/v1/groups/${created.group_id}/state`, {
      headers: { authorization: `Bearer ${charlieToken}` },
    });
    assert.equal(unauthState.status, 403);

    // 7. Timezone change: Bob (member) -> 403, Alice (admin) -> 200
    const bobTz = await fetch(`${baseUrl}/v1/groups/${created.group_id}/timezone`, {
      method: 'PATCH',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${bobToken}`,
      },
      body: JSON.stringify({ iana_timezone: 'UTC' }),
    });
    assert.equal(bobTz.status, 403);

    const aliceTz = await fetch(`${baseUrl}/v1/groups/${created.group_id}/timezone`, {
      method: 'PATCH',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${aliceToken}`,
      },
      body: JSON.stringify({ iana_timezone: 'UTC' }),
    });
    assert.equal(aliceTz.status, 200);
    assert.deepEqual(await aliceTz.json(), {
      active_timezone: 'Asia/Kolkata',
      pending_timezone: 'UTC',
    });
  });
});
