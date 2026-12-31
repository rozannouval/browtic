'use strict';

// HTTPS-only bridge for one local, OpenAI-compatible inference process.
// No page access, arbitrary forwarding, provider key pass-through or request logging.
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
const MAX = 4 * 1024 * 1024;
const PATH = '/browtic/v1/chat/completions';

function createHost({ tls, token, model, upstreamPort = 8080 }) {
  if (!token || token.length < 32 || !model || !Number.isInteger(upstreamPort) || upstreamPort < 1 || upstreamPort > 65535) {
    throw new Error('Konfigurasi host tidak lengkap.');
  }
  const auth = Buffer.from('Bearer ' + token);
  let busy = false;
  const server = https.createServer({ ...tls, minVersion: 'TLSv1.2', requestTimeout: 15000, headersTimeout: 10000 },
    async (req, res) => {
      const fail = status => { res.writeHead(status, { Connection: 'close' }); res.end(); };
      const key = Buffer.from(req.headers.authorization || '');
      if (key.length !== auth.length || !timingSafeEqual(key, auth)) return fail(401);
      if (req.url === '/browtic/v1/capabilities' && req.method === 'GET') {
        res.writeHead(200, { 'Content-Type': 'application/json' });
        return res.end(JSON.stringify({ version: 1, model, stream: true, cancel: 'disconnect' }));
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
  });
  host.listen(9443, ip, () => {
    console.log('Browtic Shared AI', ip, 9443, PATH);
    if (!env.BROWTIC_TOKEN) console.log('Kunci sesi pribadi', token);
  });
}
