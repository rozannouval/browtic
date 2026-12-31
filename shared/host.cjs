'use strict';

// HTTPS-only bridge for one local, OpenAI-compatible inference process.
// Supports revocable paired devices, single-use pairing codes, capability discovery,
// and disconnect cancellation. No page access, arbitrary forwarding, or request logging.
const https = require('node:https');
const http = require('node:http');
const { readFileSync } = require('node:fs');
const { timingSafeEqual, randomBytes } = require('node:crypto');
const { isIPv4 } = require('node:net');
const { pipeline } = require('node:stream/promises');
const { z } = require('zod');

const content = z.union([
  z.string().max(80000),
  z.array(z.discriminatedUnion('type', [
    z.object({ type: z.literal('text'), text: z.string().max(80000) }).strict(),
    z.object({ type: z.literal('image_url'), image_url: z.object({
      url: z.string().max(3000100).regex(/^data:image\/jpeg;base64,[a-zA-Z0-9+/]+=*$/),
    }).strict() }).strict(),
  ])).min(1).max(10),
]);
const request = z.object({
  model: z.string().min(1).max(200),
  temperature: z.number().min(0).max(2).optional(),
  stream: z.boolean().optional(),
  messages: z.array(z.object({ role: z.enum(['system','user','assistant']), content }).strict()).min(1).max(32),
}).strict();
const pairRequest = z.object({
  code: z.string().min(6).max(64),
  deviceName: z.string().min(1).max(64).optional(),
}).strict();
const MAX = 4 * 1024 * 1024;
const PATH = '/browtic/v1/chat/completions';

function discoverUpstreamModels(upstreamPort, fallbackModel) {
  return new Promise((resolve) => {
    const req = http.request({
      method: 'GET', hostname: '127.0.0.1', port: upstreamPort, path: '/v1/models', timeout: 1500,
    }, (res) => {
      if (res.statusCode !== 200) { res.resume(); return resolve([fallbackModel]); }
      const chunks = [];
      let len = 0;
      res.on('data', c => { len += c.length; if (len < 131072) chunks.push(c); });
      res.on('end', () => {
        try {
          const parsed = JSON.parse(Buffer.concat(chunks).toString('utf8'));
          const ids = Array.isArray(parsed.data)
            ? parsed.data.map(x => String(x?.id || '')).filter(Boolean).slice(0, 20)
            : [];
          resolve(ids.length > 0 ? ids : [fallbackModel]);
        } catch {
          resolve([fallbackModel]);
        }
      });
    });
    req.once('timeout', () => { req.destroy(); resolve([fallbackModel]); });
    req.once('error', () => resolve([fallbackModel]));
    req.end();
  });
}

function createHost({ tls, token, model, upstreamPort = 8080, deviceStore = null, vision = false, maxContext = 4096 }) {
  if ((!token && !deviceStore) || (token && token.length < 32) || !model ||
      !Number.isInteger(upstreamPort) || upstreamPort < 1 || upstreamPort > 65535) {
    throw new Error('Konfigurasi host tidak lengkap.');
  }
  const staticAuth = token ? Buffer.from('Bearer ' + token) : null;
  const pairAttempts = new Map();
  let busy = false;

  const isAuthorized = (header) => {
    const raw = String(header || '');
    if (staticAuth) {
      const key = Buffer.from(raw);
      if (key.length === staticAuth.length && timingSafeEqual(key, staticAuth)) return true;
    }
    if (deviceStore && raw.startsWith('Bearer ')) {
      return Boolean(deviceStore.verifyBearer(raw.slice(7)));
    }
    return false;
  };

  const server = https.createServer({ ...tls, minVersion: 'TLSv1.2', requestTimeout: 15000, headersTimeout: 10000 },
    async (req, res) => {
      const fail = status => { res.writeHead(status, { Connection: 'close' }); res.end(); };

      // Single-use pairing endpoint (rate-limited per client IP, no prior Bearer required).
      if (req.url === '/browtic/v1/pair' && req.method === 'POST') {
        if (!deviceStore) return fail(404);
        const ip = String(req.socket.remoteAddress || 'unknown');
        const now = Date.now();
        const history = (pairAttempts.get(ip) || []).filter(t => now - t < 60_000);
        if (history.length >= 5) return fail(429);
        history.push(now);
        pairAttempts.set(ip, history);
        if (!/^application\/json\b/i.test(req.headers['content-type'] || '')) return fail(415);
        try {
          const chunks = [];
          let len = 0;
          for await (const part of req) {
            len += part.length;
            if (len > 4096) return fail(413);
            chunks.push(part);
          }
          const parsed = pairRequest.safeParse(JSON.parse(Buffer.concat(chunks).toString('utf8')));
          if (!parsed.success) return fail(400);
          const issued = deviceStore.redeemPairing(parsed.data.code, parsed.data.deviceName || 'Browtic Android', now);
          if (!issued) return fail(401);
          res.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
          return res.end(JSON.stringify({
            deviceId: issued.deviceId,
            token: issued.token,
            model,
            capabilities: { version: 2, model, vision: Boolean(vision), maxContext, stream: true, cancel: 'disconnect' },
          }));
        } catch {
          return fail(400);
        }
      }

      if (!isAuthorized(req.headers.authorization)) return fail(401);
      if (req.url === '/browtic/v1/health' && req.method === 'GET') {
        res.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
        return res.end(JSON.stringify({ ok: true, busy, model }));
      }
      if (req.url === '/browtic/v1/capabilities' && req.method === 'GET') {
        const models = await discoverUpstreamModels(upstreamPort, model);
        res.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
        return res.end(JSON.stringify({
          version: 2,
          model,
          models,
          vision: Boolean(vision),
          maxContext,
          stream: true,
          cancel: 'disconnect',
          busy,
        }));
      }
      if (req.method !== 'POST' || req.url !== PATH) return fail(404);
      if (!/^application\/json\b/i.test(req.headers['content-type'] || '')) return fail(415);
      if (Number(req.headers['content-length']) > MAX) return fail(413);
      if (busy) return fail(429);
      busy = true;
      const abort = new AbortController();
      const timer = setTimeout(() => { abort.abort(); req.destroy(); }, 60000);
      res.once('close', () => abort.abort());
      try {
        const parts = [];
        let size = 0;
        for await (const part of req) {
          size += part.length;
          if (size > MAX) return fail(413);
          parts.push(part);
        }
        const parsed = request.safeParse(JSON.parse(Buffer.concat(parts).toString('utf8')));
        if (!parsed.success || parsed.data.model !== model) return fail(400);
        const data = JSON.stringify({ ...parsed.data, max_tokens: 1536 });
        const upstream = await new Promise((resolve, reject) => {
          const call = http.request({
            method: 'POST', hostname: '127.0.0.1', port: upstreamPort, path: '/v1/chat/completions',
            signal: abort.signal, headers: { 'Content-Type': 'application/json' },
          }, resolve);
          call.once('error', reject);
          call.end(data);
        });
        const type = String(upstream.headers['content-type'] || '').split(';')[0].trim().toLowerCase();
        if (upstream.statusCode !== 200 || !['text/event-stream','application/json'].includes(type)) {
          upstream.destroy();
          return fail(502);
        }
        res.writeHead(200, { 'Content-Type': type, 'Cache-Control': 'no-store' });
        await pipeline(upstream, res, { signal: abort.signal });
      } catch (e) {
        if (!res.headersSent && !res.destroyed) fail(e instanceof SyntaxError ? 400 : 502);
        else res.destroy();
      } finally {
        clearTimeout(timer);
        busy = false;
      }
    });
  return server;
}
module.exports = { createHost, PATH };

if (require.main === module) {
  const env = process.env;
  const ip = env.BROWTIC_BIND || '127.0.0.1';
  if (!isIPv4(ip) || !/^(127\.0\.0\.1$|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(ip)) {
    throw new Error('Pilih alamat IPv4 privat atau loopback.');
  }
  if (!env.BROWTIC_CERT || !env.BROWTIC_KEY || !env.BROWTIC_MODEL) throw new Error('Baca shared/README.md untuk konfigurasi TLS dan model.');
  const token = env.BROWTIC_TOKEN || randomBytes(32).toString('base64url');
  const host = createHost({
    token, model: env.BROWTIC_MODEL,
    upstreamPort: Number(env.BROWTIC_LOCAL_PORT || 8080),
    tls: { cert: readFileSync(env.BROWTIC_CERT), key: readFileSync(env.BROWTIC_KEY) },
    vision: env.BROWTIC_VISION === '1',
  });
  host.listen(9443, ip, () => {
    console.log('Browtic Shared AI', ip, 9443, PATH);
    if (!env.BROWTIC_TOKEN) console.log('Kunci sesi pribadi', token);
  });
}
