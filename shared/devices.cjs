'use strict';

// Revocable device store and single-use pairing code manager for Browtic Shared AI.
// Stores only SHA-256 token hashes on disk (atomic write-tmp-rename), never plaintext tokens.
const { createHash, randomBytes, timingSafeEqual } = require('node:crypto');
const { readFileSync, writeFileSync, renameSync, mkdirSync, existsSync } = require('node:fs');
const { dirname } = require('node:path');

function hashToken(token) {
  return createHash('sha256').update(String(token), 'utf8').digest('hex');
}

function safeHexEqual(a, b) {
  const ab = Buffer.from(String(a || ''), 'hex');
  const bb = Buffer.from(String(b || ''), 'hex');
  if (ab.length === 0 || ab.length !== bb.length) return false;
  return timingSafeEqual(ab, bb);
}

class DeviceStore {
  constructor(stateFile = null) {
    this.stateFile = stateFile;
    this.devices = [];
    this.pairings = new Map();
    if (stateFile && existsSync(stateFile)) {
      try {
        const parsed = JSON.parse(readFileSync(stateFile, 'utf8'));
        if (Array.isArray(parsed.devices)) this.devices = parsed.devices;
      } catch {
        this.devices = [];
      }
    }
  }

  _persist() {
    if (!this.stateFile) return;
    mkdirSync(dirname(this.stateFile), { recursive: true });
    const tmp = this.stateFile + '.tmp';
    writeFileSync(tmp, JSON.stringify({ version: 1, devices: this.devices }, null, 2), 'utf8');
    renameSync(tmp, this.stateFile);
  }

  createPairing(ttlMs = 300_000, nowMs = Date.now()) {
    const code = randomBytes(9).toString('base64url'); // 12 URL-safe chars, 72 bits entropy
    const expiresAt = nowMs + ttlMs;
    this.pairings.set(hashToken(code), { expiresAt, used: false });
    return { code, expiresAt };
  }

  redeemPairing(code, deviceName = 'Browtic Device', nowMs = Date.now()) {
    const key = hashToken(String(code || '').trim());
    const entry = this.pairings.get(key);
    if (!entry || entry.used || nowMs > entry.expiresAt) {
      return null;
    }
    // Single-use: invalidate immediately before issuing the device token.
    entry.used = true;
    this.pairings.delete(key);
    const deviceId = 'dev_' + randomBytes(6).toString('hex');
    const token = randomBytes(32).toString('base64url');
    this.devices.push({
      id: deviceId,
      name: String(deviceName || 'Browtic Device').slice(0, 64),
      tokenHash: hashToken(token),
      createdAt: nowMs,
      lastSeenAt: nowMs,
      revoked: false,
    });
    this._persist();
    return { deviceId, token };
  }

  verifyBearer(token, nowMs = Date.now()) {
    const candidateHash = hashToken(token);
    for (const dev of this.devices) {
      if (!dev.revoked && safeHexEqual(dev.tokenHash, candidateHash)) {
        dev.lastSeenAt = nowMs;
        return dev;
      }
    }
    return null;
  }

  revoke(deviceId) {
    const dev = this.devices.find(d => d.id === deviceId);
    if (!dev || dev.revoked) return false;
    dev.revoked = true;
    this._persist();
    return true;
  }

  list() {
    return this.devices.map(({ tokenHash: _, ...pub }) => pub);
  }
}

module.exports = { DeviceStore };
