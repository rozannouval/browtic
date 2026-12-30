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

    // 1. Local demo pages one.html & two.html
    await page.route('**/*', (r) =>
      r.fulfill({ path: 'src/main/assets/' + (r.request().url().endsWith('=2') ? 'two' : 'one') + '.html' })
    );
    await page.goto('https://demo.invalid/?page=1');
    const first = await callDom('scan_questions');
    assert.equal(first.qs.length, 1);
    assert.deepEqual(first.qs[0].options, ['Osaka', 'Tokyo']);
    assert.deepEqual(first.links, ['https://demo.invalid/?page=2']);
    const fill1 = await callDom('fill_questions', { answers: [{ id: 1, choices: [2] }], allowSubmit: false });
    assert.equal(fill1.filled, 1);
    assert.equal(await page.locator('input').last().isChecked(), true);

    await page.goto(first.links[0]);
    const second = await callDom('scan_questions');
    assert.equal(second.qs[0].type, 'text');
    const fill2 = await callDom('fill_questions', { answers: [{ id: 1, text: '36' }], allowSubmit: false });
    assert.equal(fill2.filled, 1);
    assert.equal(await page.locator('input').inputValue(), '36');

    // 2. React-style custom clickable DIV/BUTTON option cards (NO <input> elements!) + contenteditable + allowSubmit guardrail
    await page.setContent(`
      <main>
        <div class="quiz-item">
          <p class="prompt">1. Planet terbesar di tata surya?</p>
          <div class="option-card" role="radio" tabindex="0" onclick="window.picked=1;this.setAttribute('aria-checked','true')">Mars</div>
          <div class="option-card" role="radio" tabindex="0" onclick="window.picked=2;this.setAttribute('aria-checked','true')">Jupiter</div>
          <div class="option-card" role="radio" tabindex="0" onclick="window.picked=3;this.setAttribute('aria-checked','true')">Bumi</div>
        </div>
        <div class="soal-box">
          <p>2. Jelaskan singkat fotosintesis!</p>
          <div id="essay" contenteditable="true" style="min-height:40px;border:1px solid #ccc;"></div>
        </div>
        <div class="question">
          <p>3. Pilih bahasa pemrograman JVM</p>
          <select id="lang"><option value="">-- pilih --</option><option value="kt">Kotlin</option><option value="py">Python</option></select>
        </div>
        <button id="submitBtn" onclick="window.submitted=true">Kirim Jawaban</button>
      </main>
    `);
    await page.evaluate(() => {
      window.events = [];
      window.submitted = false;
      document.getElementById('essay').addEventListener('input', () => window.events.push('essay:input'));
      document.getElementById('lang').addEventListener('change', () => window.events.push('lang:change'));
    });

    const scanCustom = await callDom('scan_questions');
    assert.equal(scanCustom.qs.length, 3, 'Should detect custom radio card, contenteditable essay, and select');
    assert.equal(scanCustom.qs[0].type, 'custom_radio');
    assert.deepEqual(scanCustom.qs[0].options, ['Mars', 'Jupiter', 'Bumi']);
    assert.equal(scanCustom.qs[1].type, 'text');
    assert.equal(scanCustom.qs[2].type, 'select');
    assert.equal(scanCustom.hasSubmitButton, true);

    const fillNoSubmit = await callDom('fill_questions', {
      answers: [
        { id: 1, choices: [2] },
        { id: 2, text: 'Proses tumbuhan mengubah cahaya menjadi energi.' },
        { id: 3, choices: [2] }
      ],
      allowSubmit: false
    });
    assert.equal(fillNoSubmit.filled, 3);
    assert.equal(fillNoSubmit.submitted, false);
    assert.equal(await page.evaluate(() => window.picked), 2);
    assert.equal(await page.evaluate(() => window.submitted), false, 'Must NEVER submit when allowSubmit is false');
    assert.equal(await page.locator('#lang').inputValue(), 'kt');
    const evs = await page.evaluate(() => window.events);
    assert(evs.includes('essay:input') && evs.includes('lang:change'), 'Framework events must fire');

    // Now test explicit allowSubmit=true
    const fillSubmit = await callDom('fill_questions', { answers: [], allowSubmit: true });
    assert.equal(fillSubmit.submitted, true);
    assert.equal(await page.evaluate(() => window.submitted), true);

    // 3. Visible CAPTCHA stops scan cleanly
    await page.evaluate(() => {
      const cap = document.createElement('div');
      cap.className = 'g-recaptcha';
      cap.style.cssText = 'width:300px;height:78px;';
      document.body.prepend(cap);
    });
    const capRes = await callDom('scan_questions');
    assert(capRes.blocker && capRes.blocker.type === 'captcha');

    console.log('PASS questions.cjs: demo pages, custom div cards, contenteditable, select, events, auto-submit guardrail, visible captcha');
  } finally {
    await browser.close();
  }
})().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
