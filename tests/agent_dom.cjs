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

    // 1. Regression test for v0.2 bug: Article with hidden login modal containing <input type="password">
    await page.setContent(`
      <header><div style="display:none" class="login-modal"><input type="password" name="pw"></div></header>
      <article>
        <h1>Perkembangan AI Agentic di Browser Modern</h1>
        <p>Browser modern kini bertransformasi dari sekadar penampil dokumen menjadi agen otonom yang mampu mengeksekusi tugas langsung di layar pengguna secara transparan, cepat, dan aman.</p>
        <p>Dengan arsitektur paralel berbasis coroutine, beberapa tab riset dapat berjalan bersamaan untuk mengumpulkan berbagai referensi jurnal tanpa mengganggu aktivitas utama pengguna.</p>
      </article>
      <footer>Hak cipta 2026</footer>
    `);
    const extracted = await callDom('extract');
    assert.equal(extracted.blocker, undefined, 'Hidden password modal must NEVER block extract!');
    assert(extracted.text.includes('Browser modern kini bertransformasi'));
    assert(!extracted.text.includes('Hak cipta 2026'));

    // 2. Live Autopilot observe -> type -> submit -> click download link simulation (Otakudesu-like flow)
    await page.setContent(`
      <form id="sf" onsubmit="event.preventDefault(); document.getElementById('res').style.display='block'; window.searched=document.getElementById('q').value;">
        <input id="q" type="text" placeholder="Cari anime...">
        <button type="submit">Cari</button>
      </form>
      <div id="res" style="display:none; margin-top:20px;">
        <a id="ep" href="https://example.com/kimetsu-no-yaiba-episode-12.mp4" onclick="event.preventDefault(); window.clickedEp=true;">Kimetsu no Yaiba Episode 12 Download 720p</a>
      </div>
    `);
    const obs1 = await callDom('observe');
    assert.equal(obs1.blocker, null);
    const searchEl = obs1.elements.find((e) => e.placeholder === 'Cari anime...');
    assert(searchEl, 'Should observe search input');

    const typeRes = await callDom('act', { type: 'type', id: searchEl.id, text: 'kimetsu no yaiba', submit: true });
    assert.equal(typeRes.ok, true);
    assert.equal(await page.evaluate(() => window.searched), 'kimetsu no yaiba');

    const obs2 = await callDom('observe');
    assert(obs2.downloadLinks.length >= 1, 'Should highlight download candidate links');
    const epLink = obs2.downloadLinks[0];
    const clickRes = await callDom('act', { type: 'click', id: epLink.id });
    assert.equal(clickRes.ok, true);
    assert.equal(await page.evaluate(() => window.clickedEp), true);

    // 3. Payment wall blocker test
    await page.setContent(`
      <div>
        <h2>Checkout</h2>
        <input autocomplete="cc-number" placeholder="Card number" style="width:240px;height:40px;">
      </div>
    `);
    const obsPay = await callDom('observe');
    assert(obsPay.blocker && obsPay.blocker.type === 'payment', 'Must detect visible payment checkout');

    // 4. Scroll & clear visuals
    await callDom('act', { type: 'scroll', direction: 'down' });
    await callDom('clear_visuals');
    const cursorExists = await page.evaluate(() => !!document.getElementById('__browtic_cursor'));
    assert.equal(cursorExists, false);

    console.log('PASS agent_dom.cjs: hidden login extract fix, observe->type->submit->click download flow, payment blocker, scroll & cleanup');
  } finally {
    await browser.close();
  }
})().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
