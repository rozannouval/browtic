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
const { DeviceStore } = require('../shared/devices.cjs');

function makeTempCert(t) {
  const dir = mkdtempSync(join(tmpdir(), 'browtic-test-'));
  const ks = join(dir, 'test.p12');
  const passphrase = randomBytes(20).toString('hex');
  t.after(() => { unlinkSync(ks); rmdirSync(dir); });
  execFileSync('keytool', ['-genkeypair', '-alias', 'test', '-keyalg', 'RSA', '-storetype', 'PKCS12',
    '-dname', 'CN=localhost', '-ext', 'SAN=ip:127.0.0.1', '-validity', '1', '-keystore', ks,
    '-storepass', passphrase], { stdio: 'pipe' });
  const ca = execFileSync('keytool', ['-exportcert', '-alias', 'test', '-rfc', '-keystore', ks, '-storepass', passphrase]);
  return { pfx: readFileSync(ks), passphrase, ca };
}

function httpsReq({ ca, port, method = 'POST', path = PATH, headers = {}, body = null, stream = false }) {
  return new Promise((resolve, reject) => {
    const req = https.request({ ca, hostname: '127.0.0.1', port, path, method, headers }, res => {
      let data = '';
      res.on('data', chunk => {
        if (stream) { res.destroy(); resolve({ status: res.statusCode, body: chunk.toString() }); }
        else data += chunk;
      });
      res.on('end', () => resolve({ status: res.statusCode, body: data }));
    });
    req.on('error', reject);
    if (body !== null) req.end(typeof body === 'string' ? body : JSON.stringify(body));
    else req.end();
  });
}

test('Shared AI authenticates, limits forwarding and cancels the local stream on disconnect', async (t) => {
  const { pfx, passphrase, ca } = makeTempCert(t);
  const token = randomBytes(32).toString('hex');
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
  const port = await listen(createHost({ tls: { pfx, passphrase }, token,
    model: 'test', upstreamPort: await listen(model) }));
  const payload = { model: 'test', messages: [{ role: 'user', content: 'latihan' }] };
  const send = (body, key = token) => httpsReq({
    ca, port, body, stream: Boolean(body.stream),
    headers: { authorization: 'Bearer ' + key, 'content-type': 'application/json' },
  }).then(r => r.status);
  assert.equal(await send(payload, 'invalid'), 401);
  assert.equal(await send({ ...payload, url: 'http://other.example/' }), 400);
  assert.equal(await send({ ...payload, model: 'unapproved' }), 400);
  assert.equal(calls, 0);
  assert.equal(await send(payload), 200);
  assert.equal(await send({ ...payload, stream: true }), 200);
  await Promise.race([cancelled, new Promise((_, reject) => setTimeout(() => reject(new Error('cancel timeout')), 3000).unref())]);
  assert.equal(calls, 2);
});

test('Shared AI pairing is single-use, reports v2 capabilities, and revocation returns 401 immediately', async (t) => {
  const { pfx, passphrase, ca } = makeTempCert(t);
  const store = new DeviceStore();
  const model = http.createServer((req, res) => {
    if (req.url === '/v1/models') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      return res.end(JSON.stringify({ data: [{ id: 'qwen-local' }, { id: 'qwen-vl' }] }));
    }
    res.writeHead(404);
    res.end();
  });
  const listen = async server => {
    t.after(() => { server.closeAllConnections(); server.close(); });
    server.listen(0, '127.0.0.1');
    await once(server, 'listening');
    return server.address().port;
  };
  const port = await listen(createHost({
    tls: { pfx, passphrase },
    model: 'qwen-local',
    upstreamPort: await listen(model),
    deviceStore: store,
    vision: true,
    maxContext: 8192,
  }));

  const { code } = store.createPairing(60_000);
  const paired = await httpsReq({
    ca, port, path: '/browtic/v1/pair',
    headers: { 'content-type': 'application/json' },
    body: { code, deviceName: 'Pixel 7' },
  });
  assert.equal(paired.status, 200);
  const info = JSON.parse(paired.body);
  assert.equal(info.model, 'qwen-local');
  assert.equal(info.capabilities.vision, true);
  assert.equal(info.capabilities.maxContext, 8192);

  // Replay of the exact same pairing code must fail immediately.
  const replay = await httpsReq({
    ca, port, path: '/browtic/v1/pair',
    headers: { 'content-type': 'application/json' },
    body: { code, deviceName: 'Attacker' },
  });
  assert.equal(replay.status, 401);

  const caps = await httpsReq({
    ca, port, method: 'GET', path: '/browtic/v1/capabilities',
    headers: { authorization: 'Bearer ' + info.token },
  });
  assert.equal(caps.status, 200);
  const capsJson = JSON.parse(caps.body);
  assert.equal(capsJson.version, 2);
  assert.deepEqual(capsJson.models, ['qwen-local', 'qwen-vl']);

  const health = await httpsReq({
    ca, port, method: 'GET', path: '/browtic/v1/health',
    headers: { authorization: 'Bearer ' + info.token },
  });
  assert.equal(health.status, 200);
  assert.equal(JSON.parse(health.body).ok, true);

  // Revoke device token -> immediate 401 on subsequent calls.
  assert.equal(store.revoke(info.deviceId), true);
  const afterRevoke = await httpsReq({
    ca, port, method: 'GET', path: '/browtic/v1/health',
    headers: { authorization: 'Bearer ' + info.token },
  });
  assert.equal(afterRevoke.status, 401);
});
