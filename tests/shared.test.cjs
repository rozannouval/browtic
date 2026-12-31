'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const https = require('node:https');
const { once } = require('node:events');
const { execFileSync } = require('node:child_process');
const { mkdtempSync, readFileSync, unlinkSync, rmdirSync } = require('node:fs');
const { tmpdir } = require('node:os');
const { join } = require('node:path');
const { randomBytes } = require('node:crypto');
const { createHost, PATH } = require('../shared/host.cjs');

test('Shared AI authenticates, limits forwarding and cancels the local stream on disconnect', async (t) => {
  const dir = mkdtempSync(join(tmpdir(), 'browtic-test-'));
  const ks = join(dir, 'test.p12');
  const passphrase = randomBytes(20).toString('hex');
  const token = randomBytes(32).toString('hex');
  t.after(() => { unlinkSync(ks); rmdirSync(dir); });
  execFileSync('keytool', ['-genkeypair', '-alias', 'test', '-keyalg', 'RSA', '-storetype', 'PKCS12',
    '-dname', 'CN=localhost', '-ext', 'SAN=ip:127.0.0.1', '-validity', '1', '-keystore', ks,
    '-storepass', passphrase], { stdio: 'pipe' });
  const ca = execFileSync('keytool', ['-exportcert', '-alias', 'test', '-rfc', '-keystore', ks, '-storepass', passphrase]);
  let calls = 0;
  let closed;
  const cancelled = new Promise(resolve => { closed = resolve; });
  const model = http.createServer(async (req, res) => {
    calls++;
    assert.equal(req.url, '/v1/chat/completions');
    assert.equal(req.headers.authorization, undefined);
    let body = '';
    for await (const part of req) body += part;
    if (JSON.parse(body).stream) {
      res.writeHead(200, { 'Content-Type': 'text/event-stream' });
      res.once('close', closed);
      res.write('data: test\n\n');
    } else {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end('{"choices":[]}');
    }
  });
  const listen = async server => {
    t.after(() => { server.closeAllConnections(); server.close(); });
    server.listen(0, '127.0.0.1');
    await once(server, 'listening');
    return server.address().port;
  };
  const port = await listen(createHost({ tls: { pfx: readFileSync(ks), passphrase }, token,
    model: 'test', upstreamPort: await listen(model) }));
  const payload = { model: 'test', messages: [{ role: 'user', content: 'latihan' }] };
  const send = (body, key = token) => new Promise((resolve, reject) => {
    const req = https.request({ ca, hostname: '127.0.0.1', port, path: PATH, method: 'POST',
      headers: { authorization: 'Bearer ' + key, 'content-type': 'application/json' } }, res => {
      res.on('data', () => { if (body.stream) { res.destroy(); resolve(res.statusCode); } });
      res.on('end', () => resolve(res.statusCode));
    });
    req.on('error', reject);
    req.end(JSON.stringify(body));
  });
  assert.equal(await send(payload, 'invalid'), 401);
  assert.equal(await send({ ...payload, url: 'http://other.example/' }), 400);
  assert.equal(await send({ ...payload, model: 'unapproved' }), 400);
  assert.equal(calls, 0);
  assert.equal(await send(payload), 200);
  assert.equal(await send({ ...payload, stream: true }), 200);
  await Promise.race([cancelled, new Promise((_,reject)=> setTimeout(() => reject(new Error('cancel timeout')), 3000).unref())]);
  assert.equal(calls, 2);
});
