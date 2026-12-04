import crypto from 'node:crypto';

export interface JwtPayload {
  sub: string;
  name?: string;
  exp?: number;
  iat?: number;
}

function base64UrlEncode(input: Buffer | string): string {
  return Buffer.from(input).toString('base64url');
}

function base64UrlDecode(input: string): string {
  return Buffer.from(input, 'base64url').toString('utf8');
}

/** Signs an HMAC-SHA256 JWT for dev/test and service authentication. */
export function signJwt(payload: JwtPayload, secret: string): string {
  const header = base64UrlEncode(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const body = base64UrlEncode(JSON.stringify(payload));
  const data = `${header}.${body}`;
  const sig = crypto.createHmac('sha256', secret).update(data).digest('base64url');
  return `${data}.${sig}`;
}

/** Verifies an HMAC-SHA256 JWT and checks expiration. */
export function verifyJwt(token: string, secret: string): JwtPayload {
  const parts = token.split('.');
  if (parts.length !== 3) {
    throw new Error('Invalid JWT format');
  }
  const [headerB64, payloadB64, sigB64] = parts;
  const data = `${headerB64}.${payloadB64}`;
  const expectedSig = crypto.createHmac('sha256', secret).update(data).digest();
  const actualSig = Buffer.from(sigB64, 'base64url');

  if (
    expectedSig.length !== actualSig.length ||
    !crypto.timingSafeEqual(expectedSig, actualSig)
  ) {
    throw new Error('Invalid JWT signature');
  }

  let payload: JwtPayload;
  try {
    payload = JSON.parse(base64UrlDecode(payloadB64)) as JwtPayload;
  } catch {
    throw new Error('Invalid JWT payload');
  }

  if (typeof payload.sub !== 'string' || payload.sub.length === 0) {
    throw new Error('Invalid JWT subject');
  }
  if (typeof payload.exp !== 'number' || !Number.isFinite(payload.exp)) {
    throw new Error('JWT missing exp claim');
  }
  if (Math.floor(Date.now() / 1000) >= payload.exp) {
    throw new Error('JWT expired');
  }
  return payload;
}
