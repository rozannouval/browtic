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
    assert.equal((await callDom('fill_questions', { answers: [{ id: 1, choices: [2] }], allowSubmit: false })).filled, 1);

    // 2. Google Forms exact DOM structure (listitem > heading + nested radiogroup > radio + whsOnd input + KHxj8b textarea)
    await page.setContent(`
      <form>
        <div role="list">
          <div class="Qr7Oae" role="listitem">
            <div role="heading" class="M7eMe">1. Apa warna langit cerah?</div>
            <div role="radiogroup">
              <div role="radio" aria-label="Merah" aria-checked="false" onclick="this.setAttribute('aria-checked','true')">Merah</div>
              <div role="radio" aria-label="Biru" aria-checked="false" onclick="this.setAttribute('aria-checked','true')">Biru</div>
            </div>
          </div>
          <div class="Qr7Oae" role="listitem">
            <div role="heading" class="M7eMe">2. Sebutkan nama planet kita</div>
            <input type="text" class="whsOnd" aria-label="Jawaban Anda">
          </div>
          <div class="Qr7Oae" role="listitem">
            <div role="heading" class="M7eMe">3. Jelaskan siklus air singkat!</div>
            <textarea class="KHxj8b"></textarea>
          </div>
        </div>
        <button type="button" onclick="window.submitted=true">Kirim</button>
      </form>
    `);
    const gfScan = await callDom('scan_questions');
    assert.equal(gfScan.qs.length, 3, 'Must detect all 3 Google Forms questions without dropping heading parent!');
    assert.equal(gfScan.qs[0].question, '1. Apa warna langit cerah?');
    assert.deepEqual(gfScan.qs[0].options, ['Merah', 'Biru']);
    assert.equal(gfScan.qs[1].type, 'text');
    assert.equal(gfScan.qs[2].type, 'text');

    const gfFill = await callDom('fill_questions', {
      answers: [
        { id: 1, choices: [2] },
        { id: 2, text: 'Bumi' },
        { id: 3, text: 'Evaporasi, kondensasi, presipitasi.' }
      ],
      allowSubmit: false
    });
    assert.equal(gfFill.filled, 3);
    assert.equal(gfFill.submitted, false);
    assert.equal(await page.locator('[aria-label="Biru"]').getAttribute('aria-checked'), 'true');
    assert.equal(await page.locator('.whsOnd').inputValue(), 'Bumi');
    assert.equal(await page.locator('.KHxj8b').inputValue(), 'Evaporasi, kondensasi, presipitasi.');

    // 3. Full 50-question mixed quiz test (35 MCQs across mixed HTML + 15 essays!)
    let html50 = '<main>';
    for (let i = 1; i <= 20; i++) {
      html50 += `<div class="question"><h3>Soal ${i}. Hasil ${i}+1?</h3><label><input type="radio" name="q${i}"> ${i}</label><label><input type="radio" name="q${i}"> ${i + 1}</label></div>`;
    }
    for (let i = 21; i <= 35; i++) {
      html50 += `<div class="Qr7Oae" role="listitem"><div role="heading">${i}. Pilih B</div><div role="radiogroup"><div role="radio" aria-label="A" aria-checked="false" onclick="this.setAttribute('aria-checked','true')">A</div><div role="radio" aria-label="B" aria-checked="false" onclick="this.setAttribute('aria-checked','true')">B</div></div></div>`;
    }
    for (let i = 36; i <= 50; i++) {
      html50 += `<fieldset><legend>${i}. Tuliskan jawaban singkat ${i}</legend><input type="text" id="t${i}"></fieldset>`;
    }
    html50 += '</main>';
    await page.setContent(html50);

    const scan50 = await callDom('scan_questions');
    assert.equal(scan50.qs.length, 50, 'MUST detect all 50 questions on one page!');
    const answers50 = scan50.qs.map((q) =>
      q.type === 'text' ? { id: q.id, text: `Jawab ${q.id}` } : { id: q.id, choices: [2] }
    );
    const fill50 = await callDom('fill_questions', { answers: answers50, allowSubmit: false });
    assert.equal(fill50.filled, 50, 'MUST fill all 50 questions accurately!');
    assert.equal(await page.locator('input[name="q1"]').last().isChecked(), true);
    assert.equal(await page.locator('#t50').inputValue(), 'Jawab 50');

    // 4. Coding quiz regression: sibling <pre><code> MUST NOT be dropped, indentation preserved,
    //    answered questions flagged, and disabled "Berikutnya" button ignored (zero-loop guard)!
    await page.setContent(`
      <main>
        <div class="question">
          <h3>Soal 1</h3>
          <p>Apa output kode Python berikut?</p>
          <pre><code>def f(n):
    if n &lt;= 1:
        return 1
    return n * f(n - 1)
print(f(4))</code></pre>
          <label><input type="radio" name="py1"> 12</label>
          <label><input type="radio" name="py1"> 24</label>
          <label><input type="radio" name="py1"> 16</label>
          <label><input type="radio" name="py1"> 6</label>
        </div>
        <div class="question">
          <h3>Soal 2</h3>
          <p>Sudah dijawab</p>
          <label><input type="radio" name="done2" checked> A</label>
          <label><input type="radio" name="done2"> B</label>
        </div>
        <button disabled>Berikutnya</button>
        <button aria-disabled="true" class="disabled">Next</button>
      </main>
    `);
    const codeScan = await callDom('scan_questions');
    assert.equal(codeScan.qs.length, 2);
    assert.equal(codeScan.qs[0].hasCode, true, 'Must detect coding question');
    assert(codeScan.qs[0].question.includes('Apa output kode Python'), 'Must keep prompt prose');
    assert(codeScan.qs[0].question.includes('    if n <= 1:\n        return 1'), 'MUST preserve Python indentation & newlines inside <pre><code>!');
    assert.equal(codeScan.qs[0].answered, false);
    assert.equal(codeScan.qs[1].answered, true, 'Must flag already-answered question');
    assert.equal(codeScan.hasNextButton, false, 'Disabled Next/Berikutnya buttons MUST NOT trigger loop!');

    console.log('PASS questions.cjs: demo, Google Forms, 50/50 mixed quiz, coding <pre><code> preservation, answered flag & disabled-next guard!');
  } finally {
    await browser.close();
  }
})().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
