'use strict';

// Repeatable DOM bridge benchmark measuring median and p95 latencies in headless Chromium/Edge.
const { chromium } = require('playwright-core');
const { readFileSync, existsSync } = require('node:fs');
const { join } = require('node:path');
const { performance } = require('node:perf_hooks');

const bridge = readFileSync(join(__dirname, '../src/main/assets/agent_dom.js'), 'utf8');
const candidates = [
  process.env.BROWSER_PATH,
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
].filter(Boolean);
const executablePath = candidates.find(existsSync);

function stats(samples) {
  const sorted = [...samples].sort((a, b) => a - b);
  const pick = (p) => sorted[Math.min(sorted.length - 1, Math.floor((p / 100) * sorted.length))];
  return {
    n: samples.length,
    medianMs: Number(pick(50).toFixed(2)),
    p95Ms: Number(pick(95).toFixed(2)),
    maxMs: Number(sorted[sorted.length - 1].toFixed(2)),
  };
}

function makeQuizHtml(count) {
  return Array.from({ length: count }, (_, i) => {
    if (i % 5 === 0) {
      return `<fieldset><legend>Kode ${i + 1}</legend><pre><code>for (let j = 0; j < ${i + 2}; j++) {}</code></pre><input type="text"></fieldset>`;
    }
    return `<fieldset><legend>Pertanyaan nomor ${i + 1}?</legend>
      <label><input type="radio" name="q${i}">Pilihan A</label>
      <label><input type="radio" name="q${i}">Pilihan B</label>
      <label><input type="radio" name="q${i}">Pilihan C</label>
    </fieldset>`;
  }).join('\n');
}

async function measure(page, action, payload = {}, runs = 25) {
  // Warmup
  await page.evaluate(`(${bridge})(${JSON.stringify(action)},${JSON.stringify(payload)})`);
  const samples = [];
  for (let i = 0; i < runs; i++) {
    const t0 = performance.now();
    await page.evaluate(`(${bridge})(${JSON.stringify(action)},${JSON.stringify(payload)})`);
    samples.push(performance.now() - t0);
  }
  return stats(samples);
}

(async () => {
  const browser = await chromium.launch({ headless: true, ...(executablePath ? { executablePath } : {}) });
  try {
    const page = await browser.newPage({ viewport: { width: 393, height: 820 } });
    const results = {};

    await page.setContent(`
      <main><h1>Judul Halaman</h1>${'<p>Konten artikel panjang untuk uji observasi.</p>'.repeat(40)}
      ${Array.from({ length: 40 }, (_, i) => `<a href="https://example.org/p${i}">Tautan ${i}</a>`).join('')}
      <form role="search"><input type="search" placeholder="Cari"><button>Cari</button></form></main>
    `);
    results.observe_40_links = await measure(page, 'observe', {}, 30);
    results.extract_article = await measure(page, 'extract', {}, 30);

    for (const count of [10, 50, 100]) {
      await page.setContent(makeQuizHtml(count));
      results[`scan_questions_${count}`] = await measure(page, 'scan_questions', {}, 25);
    }

    console.log(JSON.stringify({ environment: process.platform + ' ' + process.arch, viewport: '393x820', results }, null, 2));
  } finally {
    await browser.close();
  }
})();
