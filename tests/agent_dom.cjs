const { chromium } = require('playwright-core');
const assert = require('node:assert/strict');
const fs = require('fs');

(async () => {
  const browser = await chromium.launch({
    executablePath: process.env.BROWSER_PATH || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
    headless: true,
    args: ['--no-first-run', '--disable-background-networking']
  });
  try {
    const page = await browser.newPage({ viewport: { width: 393, height: 820 } });
    const script = fs.readFileSync('src/main/assets/agent_dom.js', 'utf8');
    const callDom = (action, payload = {}) =>
      page.evaluate('(' + script + ')(' + JSON.stringify(action) + ',' + JSON.stringify(payload) + ')');

    // 1. Regression: Article with hidden login modal containing password input
    await page.setContent(`
      <header><div style="display:none"><input type="password"></div></header>
      <article>
        <h1>Browtic v0.4.0 Agentic Browser</h1>
        <p>Browtic mampu membaca artikel secara penuh tanpa terganggu modal tersembunyi, serta mengeksekusi tugas langsung di layar dengan pemblokir iklan otomatis seperti Brave.</p>
      </article>
    `);
    const ext = await callDom('extract');
    assert.equal(ext.blocker, undefined);
    assert(ext.text.includes('pemblokir iklan otomatis'));

    // 2. Brave-style clean_ads: stubborn full-screen popup overlay & locked body scroll
    await page.setContent(`
      <body style="overflow:hidden">
        <main><p>Konten utama anime episode 12</p></main>
        <ins class="adsbygoogle" style="display:block;width:300px;height:250px"></ins>
        <div id="stubborn-trap" style="position:fixed;inset:0;z-index:9999;background:rgba(0,0,0,0.6);">
          <a href="https://popads.net/click?promo=1">Klaim Hadiah! Tutup iklan</a>
        </div>
      </body>
    `);
    const cleaned = await callDom('clean_ads');
    assert(cleaned.removed >= 2, 'Should remove both adsbygoogle and stubborn overlay trap');
    assert.equal(await page.evaluate(() => !!document.getElementById('stubborn-trap')), false);
    assert.equal(await page.evaluate(() => document.body.style.overflow), '', 'Must restore body scroll lock');

    // 3. Live observe -> type -> submit -> click download link
    await page.setContent(`
      <form onsubmit="event.preventDefault(); document.getElementById('res').style.display='block'; window.searched=document.getElementById('q').value;">
        <input id="q" type="text" placeholder="Cari anime...">
        <button type="submit">Cari</button>
      </form>
      <div id="res" style="display:none">
        <a href="https://example.com/kny-ep12.mp4" onclick="event.preventDefault(); window.clickedEp=true;">Download Ep 12 720p</a>
      </div>
    `);
    const obs1 = await callDom('observe');
    const searchEl = obs1.elements.find((e) => e.placeholder === 'Cari anime...');
    await callDom('act', { type: 'type', id: searchEl.id, text: 'kny', submit: true });
    assert.equal(await page.evaluate(() => window.searched), 'kny');
    const obs2 = await callDom('observe');
    await callDom('act', { type: 'click', id: obs2.downloadLinks[0].id });
    assert.equal(await page.evaluate(() => window.clickedEp), true);

    // 4. Login wall vs allowLogin=true after user replies with credentials/instructions
    await page.setContent(`
      <form style="padding:20px;">
        <h2>LMS STMIK Login</h2>
        <input id="nim" type="text" placeholder="NIM / Username" style="width:240px;height:40px;display:block;">
        <input id="pw" type="password" placeholder="Password" style="width:240px;height:40px;display:block;">
        <button type="submit">Masuk</button>
      </form>
    `);
    const blockedObs = await callDom('observe', { allowLogin: false });
    assert(blockedObs.blocker && blockedObs.blocker.type === 'login', 'Must pause on login wall before user reply');
    const allowedObs = await callDom('observe', { allowLogin: true });
    assert.equal(allowedObs.blocker, null, 'Must allow login actions once user replied with credentials');
    assert(allowedObs.elements.some((e) => e.type === 'password'), 'Must expose password input id for filling');

    console.log('PASS agent_dom.cjs: hidden login fix, stubborn ad overlay cleaner & scroll unlock, autopilot download flow, allowLogin reply flow');
  } finally {
    await browser.close();
  }
})().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
