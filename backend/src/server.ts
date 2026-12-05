import crypto from 'node:crypto';
import http, { type IncomingMessage, type Server, type ServerResponse } from 'node:http';
import type { Duplex } from 'node:stream';
import { pathToFileURL } from 'node:url';
import { signJwt, verifyJwt } from './jwt.ts';
import { BudgetStore, HttpError } from './store.ts';
import type {
  AuthUser,
  GroupStateResponse,
  TrackingHealth,
  UsageEventInput,
  VoteChoice,
} from './types.ts';

const MAX_BODY_BYTES = 1024 * 1024;
const WS_GUID = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11';

function sendJson(res: ServerResponse, status: number, body: unknown): void {
  const data = JSON.stringify(body);
  res.writeHead(status, {
    'content-type': 'application/json; charset=utf-8',
    'content-length': Buffer.byteLength(data),
  });
  res.end(data);
}

async function readJsonBody<T>(req: IncomingMessage): Promise<T> {
  const chunks: Buffer[] = [];
  let total = 0;
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > MAX_BODY_BYTES) {
      throw new HttpError(413, 'Request body too large');
    }
    chunks.push(buf);
  }
  const raw = Buffer.concat(chunks).toString('utf8');
  if (!raw) return {} as T;
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw new HttpError(400, 'Invalid JSON body');
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
    throw new HttpError(400, 'Request body must be a JSON object');
  }
  return parsed as T;
}

function authenticate(req: IncomingMessage, jwtSecret: string): AuthUser {
  const header = req.headers.authorization;
  if (!header || !header.startsWith('Bearer ')) {
    throw new HttpError(401, 'Missing Bearer token');
  }
  const token = header.slice('Bearer '.length).trim();
  try {
    const payload = verifyJwt(token, jwtSecret);
    return {
      userId: payload.sub,
      displayName: payload.name ?? payload.sub,
    };
  } catch {
    throw new HttpError(401, 'Invalid or expired token');
  }
}

function encodeWsTextFrame(text: string): Buffer {
  const payload = Buffer.from(text, 'utf8');
  const len = payload.length;
  if (len < 126) {
    return Buffer.concat([Buffer.from([0x81, len]), payload]);
  }
  if (len < 65536) {
    const header = Buffer.alloc(4);
    header[0] = 0x81;
    header[1] = 126;
    header.writeUInt16BE(len, 2);
    return Buffer.concat([header, payload]);
  }
  const header = Buffer.alloc(10);
  header[0] = 0x81;
  header[1] = 127;
  header.writeBigUInt64BE(BigInt(len), 2);
  return Buffer.concat([header, payload]);
}

export interface AppServerOptions {
  store?: BudgetStore;
  jwtSecret?: string;
}

export function createAppServer(options: AppServerOptions = {}): Server {
  const store = options.store ?? new BudgetStore();
  const jwtSecret = options.jwtSecret ?? process.env.JWT_SECRET;
  if (!jwtSecret) {
    throw new Error('JWT_SECRET must be provided');
  }
  const wsSubscribers = new Map<string, Set<Duplex>>();

  store.events.on('group_state_updated', (state: GroupStateResponse) => {
    const sockets = wsSubscribers.get(state.group_id);
    if (!sockets || sockets.size === 0) return;
    const frame = encodeWsTextFrame(
      JSON.stringify({ type: 'group_state_updated', data: state }),
    );
    for (const sock of sockets) {
      if (!sock.destroyed) sock.write(frame);
    }
  });

  const server = http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url ?? '/', 'http://localhost');
      const method = req.method ?? 'GET';
      const path = url.pathname;

      if (method === 'GET' && path === '/health') {
        return sendJson(res, 200, { ok: true });
      }

      if (method === 'POST' && path === '/v1/auth/session' && process.env.ALLOW_DEV_AUTH !== 'false') {
        const body = await readJsonBody<{ display_name?: string; device_id?: string }>(req);
        const displayName = typeof body.display_name === 'string' ? body.display_name.trim() : '';
        if (!displayName) {
          throw new HttpError(400, 'display_name is required');
        }
        const rawDeviceId = typeof body.device_id === 'string' ? body.device_id.trim() : '';
        const userId = rawDeviceId || crypto.randomUUID();
        // shortcut: dev/local session JWT; replace with Google ID token verification before public release
        const token = signJwt(
          { sub: userId, name: displayName, exp: Math.floor(Date.now() / 1000) + 30 * 86_400 },
          jwtSecret,
        );
        return sendJson(res, 200, { token, user_id: userId, display_name: displayName });
      }

      const user = authenticate(req, jwtSecret);

      if (method === 'POST' && path === '/v1/groups') {
        const body = await readJsonBody<{
          name: string;
          iana_timezone: string;
          daily_allowance_seconds: number;
          share_usage_consent: boolean;
        }>(req);
        const created = await store.createGroup(user, body);
        return sendJson(res, 201, created);
      }

      if (method === 'POST' && path === '/v1/groups/join') {
        const body = await readJsonBody<{
          invite_code: string;
          share_usage_consent: boolean;
        }>(req);
        const joined = await store.joinGroup(user, body);
        return sendJson(res, 200, joined);
      }

      if (method === 'POST' && path === '/v1/usage-events') {
        const body = await readJsonBody<{ events: UsageEventInput[] }>(req);
        const result = await store.ingestUsageEvents(user, body.events);
        return sendJson(res, 200, result);
      }

      const stateMatch = path.match(/^\/v1\/groups\/([^/]+)\/state$/);
      if (method === 'GET' && stateMatch) {
        const state = await store.getGroupState(user, stateMatch[1]);
        return sendJson(res, 200, state);
      }

      const healthMatch = path.match(/^\/v1\/groups\/([^/]+)\/health$/);
      if (method === 'POST' && healthMatch) {
        const body = await readJsonBody<{ tracking_health: TrackingHealth }>(req);
        await store.reportHealth(user, healthMatch[1], body.tracking_health);
        res.writeHead(204);
        res.end();
        return;
      }

      const tzMatch = path.match(/^\/v1\/groups\/([^/]+)\/timezone$/);
      if (method === 'PATCH' && tzMatch) {
        const body = await readJsonBody<{ iana_timezone: string }>(req);
        const result = await store.scheduleTimezoneChange(user, tzMatch[1], body.iana_timezone);
        return sendJson(res, 200, result);
      }

      const leaveMatch = path.match(/^\/v1\/groups\/([^/]+)\/leave$/);
      if (method === 'POST' && leaveMatch) {
        await store.leaveGroup(user, leaveMatch[1]);
        res.writeHead(204);
        res.end();
        return;
      }

      const proposeMatch = path.match(/^\/v1\/groups\/([^/]+)\/proposals$/);
      if (method === 'POST' && proposeMatch) {
        const body = await readJsonBody<{
          name?: string;
          daily_allowance_seconds?: number;
          iana_timezone?: string;
        }>(req);
        const proposal = await store.createProposal(user, proposeMatch[1], body);
        return sendJson(res, 201, proposal);
      }

      const voteMatch = path.match(/^\/v1\/groups\/([^/]+)\/proposals\/([^/]+)\/vote$/);
      if (method === 'POST' && voteMatch) {
        const body = await readJsonBody<{ vote: VoteChoice }>(req);
        const result = await store.voteOnProposal(user, voteMatch[1], voteMatch[2], body.vote);
        return sendJson(res, 200, result);
      }

      const nudgeMatch = path.match(/^\/v1\/groups\/([^/]+)\/nudges$/);
      if (method === 'POST' && nudgeMatch) {
        const body = await readJsonBody<{ to_member_id: string; message: string }>(req);
        const created = await store.sendNudge(user, nudgeMatch[1], body.to_member_id, body.message);
        return sendJson(res, 201, created);
      }

      sendJson(res, 404, { error: 'Not found' });
    } catch (err) {
      if (err instanceof HttpError) {
        return sendJson(res, err.status, { error: err.message });
      }
      sendJson(res, 500, { error: 'Internal server error' });
    }
  });

  server.on('upgrade', async (req, socket) => {
    try {
      const url = new URL(req.url ?? '/', 'http://localhost');
      if (url.pathname !== '/v1/ws') {
        socket.destroy();
        return;
      }
      const groupId = url.searchParams.get('group_id');
      const wsKey = req.headers['sec-websocket-key'];
      if (!groupId || typeof wsKey !== 'string') {
        socket.destroy();
        return;
      }
      const user = authenticate(req, jwtSecret);
      await store.getGroupState(user, groupId);

      const acceptKey = crypto
        .createHash('sha1')
        .update(wsKey + WS_GUID)
        .digest('base64');

      socket.write(
        [
          'HTTP/1.1 101 Switching Protocols',
          'Upgrade: websocket',
          'Connection: Upgrade',
          `Sec-WebSocket-Accept: ${acceptKey}`,
          '',
          '',
        ].join('\r\n'),
      );

      let set = wsSubscribers.get(groupId);
      if (!set) {
        set = new Set();
        wsSubscribers.set(groupId, set);
      }
      set.add(socket);

      const cleanup = () => {
        set?.delete(socket);
        if (set?.size === 0) wsSubscribers.delete(groupId);
      };
      socket.on('close', cleanup);
      socket.on('error', cleanup);
    } catch {
      socket.destroy();
    }
  });

  return server;
}

const isMain =
  process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;

if (isMain) {
  const port = Number(process.env.PORT ?? 3000);
  const server = createAppServer();
  server.listen(port, () => {
    console.log(`Social Screentime backend listening on port ${port}`);
  });
}
