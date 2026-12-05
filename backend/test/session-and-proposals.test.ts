import { describe, it, beforeEach, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import type { Server } from 'node:http';
import { createAppServer } from '../src/server.ts';
import { BudgetStore } from '../src/store.ts';

const JWT_SECRET = 'proposals-test-secret';

describe('Session auth, invite_code, and leave group', () => {
  let server: Server;
  let baseUrl: string;

  beforeEach(async () => {
    const store = new BudgetStore(() => new Date('2026-12-04T12:00:00Z'));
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

  it('issues a working JWT via POST /v1/auth/session, exposes invite_code in state, and supports leave', async () => {
    const badRes = await fetch(`${baseUrl}/v1/auth/session`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ display_name: '   ' }),
    });
    assert.equal(badRes.status, 400);

    const authRes = await fetch(`${baseUrl}/v1/auth/session`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ display_name: 'Viral', device_id: 'dev-1' }),
    });
    assert.equal(authRes.status, 200);
    const session = (await authRes.json()) as {
      token: string;
      user_id: string;
      display_name: string;
    };
    assert.ok(session.token);
    assert.equal(session.user_id, 'dev-1');
    assert.equal(session.display_name, 'Viral');

    const createRes = await fetch(`${baseUrl}/v1/groups`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${session.token}`,
      },
      body: JSON.stringify({
        name: 'Roommates',
        iana_timezone: 'Asia/Kolkata',
        daily_allowance_seconds: 3600,
        share_usage_consent: true,
      }),
    });
    assert.equal(createRes.status, 201);
    const created = (await createRes.json()) as { group_id: string; invite_code: string };

    const stateRes = await fetch(`${baseUrl}/v1/groups/${created.group_id}/state`, {
      headers: { authorization: `Bearer ${session.token}` },
    });
    assert.equal(stateRes.status, 200);
    const state = (await stateRes.json()) as { invite_code?: string };
    assert.equal(state.invite_code, created.invite_code);

    const leaveRes = await fetch(`${baseUrl}/v1/groups/${created.group_id}/leave`, {
      method: 'POST',
      headers: { authorization: `Bearer ${session.token}` },
    });
    assert.equal(leaveRes.status, 204);

    const afterLeave = await fetch(`${baseUrl}/v1/groups/${created.group_id}/state`, {
      headers: { authorization: `Bearer ${session.token}` },
    });
    assert.equal(afterLeave.status, 403);
  });

  it('applies solo proposal immediately and resolves multi-member proposal by majority vote', async () => {
    const alice = await (
      await fetch(`${baseUrl}/v1/auth/session`, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ display_name: 'Alice', device_id: 'alice-1' }),
      })
    ).json() as { token: string };
    const bob = await (
      await fetch(`${baseUrl}/v1/auth/session`, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ display_name: 'Bob', device_id: 'bob-1' }),
      })
    ).json() as { token: string };
    const charlie = await (
      await fetch(`${baseUrl}/v1/auth/session`, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ display_name: 'Charlie', device_id: 'charlie-1' }),
      })
    ).json() as { token: string };

    const created = await (
      await fetch(`${baseUrl}/v1/groups`, {
        method: 'POST',
        headers: { 'content-type': 'application/json', authorization: `Bearer ${alice.token}` },
        body: JSON.stringify({
          name: 'Original Name',
          iana_timezone: 'UTC',
          daily_allowance_seconds: 3600,
          share_usage_consent: true,
        }),
      })
    ).json() as { group_id: string; invite_code: string };

    // Solo group: proposal applies immediately
    const soloRes = await fetch(`${baseUrl}/v1/groups/${created.group_id}/proposals`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${alice.token}` },
      body: JSON.stringify({ name: 'Solo Updated' }),
    });
    assert.equal(soloRes.status, 201);
    const soloProp = (await soloRes.json()) as { status: string };
    assert.equal(soloProp.status, 'APPROVED');

    // Bob & Charlie join -> 3 active members -> majority = 2
    for (const user of [bob, charlie]) {
      await fetch(`${baseUrl}/v1/groups/join`, {
        method: 'POST',
        headers: { 'content-type': 'application/json', authorization: `Bearer ${user.token}` },
        body: JSON.stringify({ invite_code: created.invite_code, share_usage_consent: true }),
      });
    }

    // Bob (non-admin) proposes new name + allowance -> PENDING with 1/2 YES votes
    const propRes = await fetch(`${baseUrl}/v1/groups/${created.group_id}/proposals`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${bob.token}` },
      body: JSON.stringify({ name: 'Voted Crew', daily_allowance_seconds: 7200 }),
    });
    assert.equal(propRes.status, 201);
    const prop = (await propRes.json()) as {
      proposal_id: string;
      status: string;
      yes_votes: number;
      votes_required: number;
      my_vote: string | null;
    };
    assert.equal(prop.status, 'PENDING');
    assert.equal(prop.yes_votes, 1);
    assert.equal(prop.votes_required, 2);
    assert.equal(prop.my_vote, 'YES');

    // Duplicate vote by Bob -> 409
    const dupVote = await fetch(
      `${baseUrl}/v1/groups/${created.group_id}/proposals/${prop.proposal_id}/vote`,
      {
        method: 'POST',
        headers: { 'content-type': 'application/json', authorization: `Bearer ${bob.token}` },
        body: JSON.stringify({ vote: 'YES' }),
      },
    );
    assert.equal(dupVote.status, 409);

    // Charlie votes YES -> APPROVED -> group name & daily_allowance_seconds updated
    const charlieVote = await fetch(
      `${baseUrl}/v1/groups/${created.group_id}/proposals/${prop.proposal_id}/vote`,
      {
        method: 'POST',
        headers: { 'content-type': 'application/json', authorization: `Bearer ${charlie.token}` },
        body: JSON.stringify({ vote: 'YES' }),
      },
    );
    assert.equal(charlieVote.status, 200);
    const voteResult = (await charlieVote.json()) as {
      proposal: { status: string };
      group_state: { name: string; daily_allowance_seconds: number; active_proposal: unknown };
    };
    assert.equal(voteResult.proposal.status, 'APPROVED');
    assert.equal(voteResult.group_state.name, 'Voted Crew');
    assert.equal(voteResult.group_state.daily_allowance_seconds, 7200);
    assert.equal(voteResult.group_state.active_proposal, null);

    // Next proposal rejected when 2 NO votes make majority impossible
    const prop2 = (await (
      await fetch(`${baseUrl}/v1/groups/${created.group_id}/proposals`, {
        method: 'POST',
        headers: { 'content-type': 'application/json', authorization: `Bearer ${alice.token}` },
        body: JSON.stringify({ name: 'Rejected Name' }),
      })
    ).json()) as { proposal_id: string };

    await fetch(`${baseUrl}/v1/groups/${created.group_id}/proposals/${prop2.proposal_id}/vote`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${bob.token}` },
      body: JSON.stringify({ vote: 'NO' }),
    });
    const finalNo = await fetch(
      `${baseUrl}/v1/groups/${created.group_id}/proposals/${prop2.proposal_id}/vote`,
      {
        method: 'POST',
        headers: { 'content-type': 'application/json', authorization: `Bearer ${charlie.token}` },
        body: JSON.stringify({ vote: 'NO' }),
      },
    );
    const rejected = (await finalNo.json()) as {
      proposal: { status: string };
      group_state: { name: string };
    };
    assert.equal(rejected.proposal.status, 'REJECTED');
    assert.equal(rejected.group_state.name, 'Voted Crew');
  });

  it('computes streak_days and delivers member nudges with custom comments', async () => {
    const alice = (await (
      await fetch(`${baseUrl}/v1/auth/session`, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ display_name: 'Alice', device_id: 'alice-nudge' }),
      })
    ).json()) as { token: string };
    const bob = (await (
      await fetch(`${baseUrl}/v1/auth/session`, {
        method: 'POST',
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ display_name: 'Bob', device_id: 'bob-nudge' }),
      })
    ).json()) as { token: string };

    const created = (await (
      await fetch(`${baseUrl}/v1/groups`, {
        method: 'POST',
        headers: { 'content-type': 'application/json', authorization: `Bearer ${alice.token}` },
        body: JSON.stringify({
          name: 'Streak Crew',
          iana_timezone: 'UTC',
          daily_allowance_seconds: 3600,
          share_usage_consent: true,
        }),
      })
    ).json()) as { group_id: string; invite_code: string };

    await fetch(`${baseUrl}/v1/groups/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${bob.token}` },
      body: JSON.stringify({ invite_code: created.invite_code, share_usage_consent: true }),
    });

    const initialState = (await (
      await fetch(`${baseUrl}/v1/groups/${created.group_id}/state`, {
        headers: { authorization: `Bearer ${alice.token}` },
      })
    ).json()) as {
      streak_days: number;
      members: Array<{ member_id: string; display_name: string }>;
    };
    assert.equal(initialState.streak_days, 1);
    const bobMember = initialState.members.find((m) => m.display_name === 'Bob')!;

    const emptyMsg = await fetch(`${baseUrl}/v1/groups/${created.group_id}/nudges`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${alice.token}` },
      body: JSON.stringify({ to_member_id: bobMember.member_id, message: '   ' }),
    });
    assert.equal(emptyMsg.status, 400);

    const nudgeRes = await fetch(`${baseUrl}/v1/groups/${created.group_id}/nudges`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${alice.token}` },
      body: JSON.stringify({ to_member_id: bobMember.member_id, message: 'Put the reels down!' }),
    });
    assert.equal(nudgeRes.status, 201);

    const afterState = (await (
      await fetch(`${baseUrl}/v1/groups/${created.group_id}/state`, {
        headers: { authorization: `Bearer ${bob.token}` },
      })
    ).json()) as {
      recent_nudges: Array<{ from_name: string; to_name: string; message: string }>;
    };
    assert.equal(afterState.recent_nudges.length, 1);
    assert.equal(afterState.recent_nudges[0].from_name, 'Alice');
    assert.equal(afterState.recent_nudges[0].to_name, 'Bob');
    assert.equal(afterState.recent_nudges[0].message, 'Put the reels down!');
  });
});
