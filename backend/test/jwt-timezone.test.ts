import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { signJwt, verifyJwt } from '../src/jwt.ts';
import {
  getNextResetUtc,
  getPeriodDateInTimezone,
  isValidIanaTimezone,
} from '../src/timezone.ts';

describe('jwt', () => {
  const secret = 'test-secret-key';

  it('signs and verifies a valid payload', () => {
    const token = signJwt(
      { sub: 'user-1', name: 'Rohan', exp: Math.floor(Date.now() / 1000) + 300 },
      secret,
    );
    const payload = verifyJwt(token, secret);
    assert.equal(payload.sub, 'user-1');
    assert.equal(payload.name, 'Rohan');
  });

  it('rejects a tampered token', () => {
    const token = signJwt(
      { sub: 'user-1', name: 'Rohan', exp: Math.floor(Date.now() / 1000) + 300 },
      secret,
    );
    const parts = token.split('.');
    const tampered = `${parts[0]}.${parts[1]}.invalid_signature`;
    assert.throws(() => verifyJwt(tampered, secret), /Invalid/);
  });

  it('rejects an expired token', () => {
    const token = signJwt(
      { sub: 'user-1', name: 'Rohan', exp: Math.floor(Date.now() / 1000) - 10 },
      secret,
    );
    assert.throws(() => verifyJwt(token, secret), /expired/i);
  });

  it('rejects a token missing exp claim', () => {
    const token = signJwt({ sub: 'user-1', name: 'Rohan' }, secret);
    assert.throws(() => verifyJwt(token, secret), /exp/i);
  });
});

describe('timezone', () => {
  it('validates IANA timezones', () => {
    assert.equal(isValidIanaTimezone('Asia/Kolkata'), true);
    assert.equal(isValidIanaTimezone('America/New_York'), true);
    assert.equal(isValidIanaTimezone('UTC'), true);
    assert.equal(isValidIanaTimezone('Invalid/Zone'), false);
  });

  it('computes period_date in group IANA timezone', () => {
    const utcInstant = new Date('2026-12-04T19:00:00Z');
    assert.equal(getPeriodDateInTimezone(utcInstant, 'Asia/Kolkata'), '2026-12-05');
    assert.equal(getPeriodDateInTimezone(utcInstant, 'America/New_York'), '2026-12-04');
  });

  it('computes exact UTC reset timestamp for next midnight in IANA timezone', () => {
    assert.equal(getNextResetUtc('2026-12-04', 'Asia/Kolkata'), '2026-12-04T18:30:00Z');
    assert.equal(getNextResetUtc('2026-12-04', 'UTC'), '2026-12-05T00:00:00Z');
  });
});
