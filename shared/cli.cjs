'use strict';

// Interactive setup launcher for Browtic Shared AI on Windows/macOS/Linux.
// Generates a local TLS cert with IP SAN outside the repository, prints its SHA-256 pin
// and a single-use 5-minute pairing URI (`browtic-pair://...`), and lets the user revoke devices.
const { execFileSync } = require('node:child_process');
const { createHash, randomBytes } = require('node:crypto');
const { existsSync, mkdirSync, readFileSync, writeFileSync } = require('node:fs');
const { networkInterfaces, homedir } = require('node:os');
const { join } = require('node:path');
const readline = require('node:readline');
const { createHost } = require('./host.cjs');
const { DeviceStore } = require('./devices.cjs');

function detectLanIp() {
  const ifaces = networkInterfaces();
  for (const entries of Object.values(ifaces)) {
    for (const info of entries || []) {
      if (info.family === 'IPv4' && !info.internal &&
          /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(info.address)) {
        return info.address;
      }
    }
  }
  return '127.0.0.1';
}

function ensureTlsCert(dataDir, ip) {
  const ksPath = join(dataDir, `host-${ip.replace(/\./g, '_')}.p12`);
  const passPath = join(dataDir, 'keystore.pass');
  if (!existsSync(passPath)) {
    writeFileSync(passPath, randomBytes(24).toString('hex'), { mode: 0o600 });
  }
  const passphrase = readFileSync(passPath, 'utf8').trim();
  if (!existsSync(ksPath)) {
    execFileSync('keytool', [
      '-genkeypair', '-alias', 'browtic-shared', '-keyalg', 'RSA', '-keysize', '2048',
      '-storetype', 'PKCS12', '-dname', 'CN=Browtic Shared AI',
      '-ext', `SAN=ip:${ip}`, '-validity', '365',
      '-keystore', ksPath, '-storepass', passphrase,
    ], { stdio: 'inherit' });
  }
  const der = execFileSync('keytool', [
    '-exportcert', '-alias', 'browtic-shared', '-keystore', ksPath, '-storepass', passphrase,
  ]);
  const fingerprint = createHash('sha256').update(der).digest('hex');
  return { pfx: readFileSync(ksPath), passphrase, fingerprint };
}

function printPairing(ip, port, fp, model, store) {
  const { code, expiresAt } = store.createPairing(300_000);
  const qs = new URLSearchParams({ host: ip, port: String(port), fp, code, model });
  console.log('\n--- Tautan Pairing (sekali pakai, berlaku 5 menit) ---');
  console.log(`browtic-pair://pair?${qs.toString()}`);
  console.log(`Berakhir pada: ${new Date(expiresAt).toLocaleTimeString()}`);
  console.log('Tempel tautan di atas pada Browtic Android: Setelan -> Agentic AI -> Shared AI (Laptop).\n');
}

function main() {
  const env = process.env;
  const ip = env.BROWTIC_BIND || detectLanIp();
  const port = Number(env.BROWTIC_PORT || 9443);
  const model = env.BROWTIC_MODEL || 'local-model';
  const upstreamPort = Number(env.BROWTIC_LOCAL_PORT || 8080);
  const vision = env.BROWTIC_VISION === '1';
  const dataDir = env.BROWTIC_DATA_DIR ||
    join(env.LOCALAPPDATA || homedir(), 'BrowticSharedAI');
  mkdirSync(dataDir, { recursive: true });

  const tls = ensureTlsCert(dataDir, ip);
  const store = new DeviceStore(join(dataDir, 'devices.json'));
  const server = createHost({
    tls: { pfx: tls.pfx, passphrase: tls.passphrase },
    model,
    upstreamPort,
    deviceStore: store,
    vision,
  });

  server.listen(port, ip, () => {
    console.log(`Browtic Shared AI aktif di https://${ip}:${port}`);
    console.log(`Model: ${model} | Upstream: 127.0.0.1:${upstreamPort} | Vision: ${vision}`);
    console.log(`SHA-256 TLS Pin: ${tls.fingerprint}`);
    printPairing(ip, port, tls.fingerprint, model, store);
    console.log('Perintah terminal: pair | devices | revoke <id> | quit');
  });

  const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
  rl.on('line', (line) => {
    const [cmd, arg] = line.trim().split(/\s+/);
    if (cmd === 'pair') {
      printPairing(ip, port, tls.fingerprint, model, store);
    } else if (cmd === 'devices') {
      console.table(store.list());
    } else if (cmd === 'revoke' && arg) {
      console.log(store.revoke(arg) ? `Perangkat ${arg} dicabut.` : 'Perangkat tidak ditemukan.');
    } else if (cmd === 'quit' || cmd === 'exit') {
      rl.close();
      server.close(() => process.exit(0));
    }
  });
}

if (require.main === module) main();
