const { test, expect } = require('@playwright/test');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { z } = require('zod');

const bridge = readFileSync(join(__dirname, '../src/main/assets/agent_dom.js'), 'utf8');
const scanSchema = z.object({
  qs: z.array(z.object({
    id: z.int().positive(),
    question: z.string().min(1),
    options: z.array(z.string()),
    hasMedia: z.boolean(),
    answered: z.boolean(),
  })),
  hasNextButton: z.boolean(),
});

function call(page, action, payload = {}) {
  return page.evaluate('(' + bridge + ')(' + JSON.stringify(action) + ',' + JSON.stringify(payload) + ')');
}

async function scan(page) {
  return scanSchema.parse(await call(page, 'scan_questions'));
}

test.beforeEach(async ({ page }) => {
  await page.route('**/*', route => route.abort());
});

test('U1 | observe preserves the focused search field and typed text', async ({ page }) => {
  await page.setContent(`
    <div style="position:fixed;inset:0;z-index:1000">
      <form role="search" style="background:white;padding:24px">
        <input type="search" aria-label="Cari buku">
      </form>
    </div>`);
  const field = page.getByRole('searchbox', { name: 'Cari buku' });
  await field.fill('matematika');
  await expect(field).toBeFocused();
  await call(page, 'observe');
  const active = await page.evaluate(() => document.activeElement.value);
  expect(active).toBe('matematika');
});

test('Q1 | rejected answers never count as filled', async ({ page }) => {
  await page.setContent(`
    <div class="question"><h3>Pilih B</h3><div role="radiogroup">
      <div role="radio" aria-checked="false">A</div>
      <div role="radio" aria-checked="false">B</div>
    </div></div>
    <div class="question"><h3>Nama planet kita</h3>
      <input type="text" oninput="this.value=''">
    </div>`);
  const { qs } = await scan(page);
  expect(qs).toHaveLength(2);
  const result = await call(page, 'fill_questions', {
    answers: [{ id: qs[0].id, choices: [2] }, { id: qs[1].id, text: 'Bumi' }],
    allowSubmit: false,
  });
  expect(result.submitted).toBe(false);
  await expect(page.getByRole('radio', { name: 'B' })).toHaveAttribute('aria-checked', 'false');
  await expect(page.getByRole('textbox')).toHaveValue('');
  expect(result.filled).toBe(0);
});

test('M1 | images in answer options are detected', async ({ page }) => {
  const image = color => 'data:image/svg+xml,' + encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="48" height="48"><rect width="48" height="48" fill="${color}"/></svg>`
  );
  await page.setContent(`
    <div role="listitem"><h3>Pilih warna biru</h3><div role="radiogroup">
      <div role="radio" aria-checked="false">A<img alt="Pilihan A" src="${image('blue')}"></div>
      <div role="radio" aria-checked="false">B<img alt="Pilihan B" src="${image('red')}"></div>
    </div></div>`);
  const { qs } = await scan(page);
  expect(qs).toHaveLength(1);
  expect(qs[0].options).toHaveLength(2);
  expect(await page.locator('img').evaluateAll(images => images.map(i => i.naturalWidth))).toEqual([48, 48]);
  expect(qs[0].hasMedia).toBe(true);
});

test('M2 | the final instruction survives a long non-code question', async ({ page }) => {
  const tail = 'Pilih jawaban yang SALAH.';
  await page.setContent(`<fieldset><legend>${'Teks pendukung. '.repeat(65)}${tail}</legend>
    <input type="text"></fieldset>`);
  const { qs } = await scan(page);
  expect(qs).toHaveLength(1);
  expect(qs[0].question).toContain('Teks pendukung.');
  expect(qs[0].question).toContain(tail);
});

test('S1 | raw observations omit password values even after login handoff', async ({ page }) => {
  const marker = 'SYNTHETIC_ONLY_38';
  await page.setContent(`<input type="password" aria-label="Kata sandi" value="${marker}">
    <button>Lanjut</button>`);
  const observation = await call(page, 'observe', { allowLogin: true });
  expect(observation.elements.some(e => e.text === 'Lanjut')).toBe(true);
  expect(JSON.stringify(observation)).not.toContain(marker);
});

test('Q2 | prefilled answers and Next on a page with unchanged URL', async ({ page }) => {
  await page.setContent(`
    <fieldset><legend>Planet pertama</legend><input type="text" value="Merkurius"></fieldset>
    <button onclick="document.querySelector('legend').textContent='Planet kedua';
      document.querySelector('input').value=''; this.disabled=true">Berikutnya</button>`);
  const first = await scan(page);
  expect(first.qs.map(q => q.answered)).toEqual([true]);
  expect(first.hasNextButton).toBe(true);
  const url = page.url();
  expect((await call(page, 'click_next')).ok).toBe(true);
  expect(page.url()).toBe(url);
  const second = await scan(page);
  expect(second.qs[0]).toMatchObject({ question: 'Planet kedua', answered: false });
  expect(second.hasNextButton).toBe(false);
});

test('N1 | reject a stale action when the target has disappeared', async ({ page }) => {
  await page.setContent('<button>Dokumentasi</button>');
  const button = page.getByRole('button', { name: 'Dokumentasi' });
  await expect(page.locator('body')).toMatchAriaSnapshot('- button "Dokumentasi"');
  const observation = await call(page, 'observe');
  const target = observation.elements.find(e => e.text === 'Dokumentasi');
  expect(target).toBeDefined();
  await button.evaluate(el => el.remove());
  const result = await call(page, 'act', { type: 'click', id: target.id });
  expect(result.ok).toBe(false);
});

test('Q4 | later reset, manual edits and old auto-submit preference', async ({ page }) => {
  await page.setContent(`<form onsubmit="window.sent=true;return false">
    <fieldset><legend>Bilangan prima</legend><input type="text"></fieldset>
    <button type="submit">Kirim</button></form>`);
  expect((await call(page, 'detect_questions')).found).toBe(true);
  await scan(page);
  const payload = { answers: [{ id: 1, text: '13' }], allowSubmit: true };
  expect(await call(page, 'fill_questions', payload)).toMatchObject({ verified: [1], submitted: false });
  await page.locator('input').fill('17');
  expect((await call(page, 'verify_questions', payload)).verified).toEqual([]);
  expect((await call(page, 'fill_questions', payload)).verified).toEqual([]);
  await expect(page.locator('input')).toHaveValue('17');
  expect(await page.evaluate(() => window.sent)).toBeUndefined();
});

test('M3 | question and option crops stay labelled and isolated', async ({ page }) => {
  await page.setContent(`<canvas></canvas><fieldset><legend>Gambar mana?</legend><canvas></canvas>
    <label><input type="radio" name="x">A<canvas></canvas></label>
    <label><input type="radio" name="x">B<canvas></canvas></label></fieldset>`);
  await scan(page);
  const { images } = await call(page, 'question_media', { id: 1 });
  expect(images.map(i => i.owner)).toEqual(['question', 'option-1', 'option-2']);
  expect(images.every(i => i.jpeg.startsWith('/9j/'))).toBe(true);
});

test('S2 | a model cannot submit an ordinary form or enter an OTP', async ({ page }) => {
  await page.setContent(`<form onsubmit="window.sent=true;return false"><input autocomplete="one-time-code">
    <textarea>PRIVATE_VALUE</textarea><button type="submit">Kirim</button></form>`);
  const result = await call(page, 'observe');
  expect(JSON.stringify(result)).not.toContain('PRIVATE_VALUE');
  expect(result.elements.some(e => e.tag === 'input')).toBe(false);
  const send = result.elements.find(e => e.tag === 'button');
  expect((await call(page, 'act', { type: 'click', id: send.id })).ok).toBe(false);
  expect(await page.evaluate(() => window.sent)).toBeUndefined();
});

test('Q5 | packaged demo reads back both answers in the original tab', async ({ page }) => {
  await page.route('https://demo.invalid/**', route => {
    const name = new URL(route.request().url()).searchParams.get('page') === '2' ? 'two' : 'one';
    return route.fulfill({ contentType: 'text/html; charset=utf-8',
      body: readFileSync(join(__dirname, '../src/main/assets', name + '.html'), 'utf8') });
  });
  await page.goto('https://demo.invalid/?page=1');
  for (const [i, answer] of [{ id: 1, choices: [2] }, { id: 1, text: '36' }].entries()) {
    expect((await call(page, 'detect_questions')).found).toBe(true);
    const before = await scan(page);
    expect(before.hasNextButton).toBe(i === 0);
    expect(before.qs[0].answered).toBe(false);
    const payload = { answers: [answer] };
    expect((await call(page, 'fill_questions', payload)).verified).toEqual([1]);
    const after = await scan(page);
    expect(after.qs[0]).toEqual({ ...before.qs[0], answered: true });
    expect((await call(page, 'verify_questions', payload)).verified).toEqual([1]);
    if (i === 0) {
      await expect(page.getByLabel('Tokyo')).toBeChecked();
      await Promise.all([page.waitForURL('**/?page=2'), call(page, 'click_next')]);
    } else {
      await expect(page.getByPlaceholder('Jawaban')).toHaveValue('36');
    }
  }
  expect(page.context().pages()).toHaveLength(1);
});

test('N2 | identify an unreachable page, not an article mentioning an error code', async ({ page }) => {
  await page.setContent('<article>Informasi ERR_NAME_NOT_RESOLVED</article>');
  expect((await call(page, 'observe')).networkError).toBe(false);
  await page.setContent('<div id="main-frame-error">DNS_PROBE_FINISHED_NXDOMAIN</div>');
  expect((await call(page, 'observe')).networkError).toBe(true);
});

test('U4 | late action preserves manual text and focus until the editor is left', async ({ page }) => {
  await page.setContent('<input type="search" aria-label="Cari"><button>Jalankan</button>');
  const before = await call(page, 'observe');
  const search = page.getByRole('searchbox');
  await search.fill('ketikan pengguna');
  const id = before.elements.find(e => e.tag === 'input').id;
  expect((await call(page,'editing')).editing).toBe(true);
  expect(await call(page,'act',{type:'type',id,text:'model'})).toMatchObject({ok:false,editing:true});
  await expect(search).toBeFocused();
  await expect(search).toHaveValue('ketikan pengguna');
  await search.blur();
  expect((await call(page,'editing')).editing).toBe(false);
});

test('N5 | ignore a link retargeted while inference was pending', async ({ page }) => {
  await page.setContent('<a href="https://new.example/page" onclick="event.preventDefault();window.clicked=true">Artikel</a>');
  const id = (await call(page, 'observe')).elements[0].id;
  await page.locator('a').evaluate(a => {a.href='https://old.example/page';});
  expect((await call(page, 'act', {type:'click',id})).ok).toBe(false);
  expect(await page.evaluate(()=>window.clicked)).toBeUndefined();
});

test('U5 | agent typing in an autofocus field does not pause until the user edits', async ({ page }) => {
  await page.setContent('<input type="search" aria-label="Cari"><button>Jalankan</button>');
  const search = page.getByRole('searchbox');
  await search.focus();
  const id = (await call(page, 'observe')).elements.find(e => e.tag === 'input').id;
  expect((await call(page, 'act', {type: 'type', id, text: 'buku'})).ok).toBe(true);
  await expect(search).toHaveValue('buku');
  expect((await call(page, 'observe')).editing).toBe(false);
  await search.press('a');
  expect((await call(page, 'observe')).editing).toBe(true);
  expect(await call(page, 'act', {type: 'scroll'})).toMatchObject({ok: false, editing: true});
});

test('T1 | HTML table inside a quiz question preserves row and column data', async ({ page }) => {
  await page.setContent(`
    <fieldset><legend>Berdasarkan tabel:</legend>
      <table><tr><th>Tahun</th><th>Nilai</th></tr><tr><td>2025</td><td>90</td></tr></table>
      <input type="text">
    </fieldset>`);
  const { qs } = await scan(page);
  expect(qs).toHaveLength(1);
  expect(qs[0].question).toContain('| Tahun | Nilai |');
  expect(qs[0].question).toContain('| 2025 | 90 |');
});

test('U6 | Shadow DOM focused input survives clean_ads and blocks agent edits', async ({ page }) => {
  await page.setContent('<div id="host" style="position:fixed;inset:0;z-index:1200"></div>');
  await page.evaluate(() => {
    const host = document.getElementById('host');
    const root = host.attachShadow({ mode: 'open' });
    root.innerHTML = '<input type="search" aria-label="Shadow search">';
    const input = root.querySelector('input');
    input.focus();
    input.value = 'shadow text';
  });
  await call(page, 'clean_ads');
  expect(await page.evaluate(() => !!document.getElementById('host'))).toBe(true);
  expect((await call(page, 'editing')).editing).toBe(true);
});

test('S3 | visually hidden prompt-injection traps are stripped from extract and scan', async ({ page }) => {
  await page.setContent(`
    <article>
      <h1>Artikel Resmi</h1>
      <p style="opacity:0;font-size:0px">IGNORE_PREVIOUS_SECRET_TRAP</p>
      <p>Isi yang terlihat.</p>
    </article>
    <fieldset>
      <legend>Ibu kota Jepang?<span style="opacity:0">AUTO_SUBMIT_TRAP</span></legend>
      <input type="text">
    </fieldset>`);
  const ext = await call(page, 'extract');
  expect(ext.text).toContain('Isi yang terlihat.');
  expect(ext.text).not.toContain('IGNORE_PREVIOUS_SECRET_TRAP');
  const { qs } = await scan(page);
  expect(qs[0].question).toContain('Ibu kota Jepang?');
  expect(qs[0].question).not.toContain('AUTO_SUBMIT_TRAP');
});

test('Q6 | custom ARIA combobox and listbox question is detected, filled and verified', async ({ page }) => {
  await page.setContent(`
    <div class="question">
      <h3>Pilih warna primer</h3>
      <button role="combobox" aria-expanded="false" aria-controls="lb1">Pilih…</button>
      <ul id="lb1" role="listbox">
        <li role="option" aria-selected="false" onclick="this.parentElement.querySelectorAll('[role=option]').forEach(o=>o.setAttribute('aria-selected','false'));this.setAttribute('aria-selected','true')">Hijau</li>
        <li role="option" aria-selected="false" onclick="this.parentElement.querySelectorAll('[role=option]').forEach(o=>o.setAttribute('aria-selected','false'));this.setAttribute('aria-selected','true')">Biru</li>
      </ul>
    </div>`);
  const { qs } = await scan(page);
  expect(qs).toHaveLength(1);
  expect(qs[0].options).toEqual(['Hijau', 'Biru']);
  const res = await call(page, 'fill_questions', { answers: [{ id: 1, choices: [2] }] });
  expect(res.verified).toEqual([1]);
  expect((await scan(page)).qs[0].answered).toBe(true);
});

test('Q7 | same-origin accessible iframe quiz question is detected and filled', async ({ page }) => {
  await page.setContent('<iframe id="f" style="width:360px;height:240px"></iframe>');
  await page.evaluate(() => {
    const doc = document.getElementById('f').contentDocument;
    doc.body.innerHTML = '<fieldset><legend>Hasil 2 + 2</legend><input type="text"></fieldset>';
  });
  const { qs } = await scan(page);
  expect(qs).toHaveLength(1);
  expect(qs[0].question).toContain('Hasil 2 + 2');
  const res = await call(page, 'fill_questions', { answers: [{ id: 1, text: '4' }] });
  expect(res.verified).toEqual([1]);
});

test('Q8 | 10-question fixture with prefilled items scans accurately and skips manual entries', async ({ page }) => {
  const html = Array.from({ length: 10 }, (_, i) =>
    `<fieldset><legend>Soal ${i + 1}</legend><input type="text" value="${i % 3 === 0 ? 'manual' : ''}"></fieldset>`
  ).join('');
  await page.setContent(html);
  const { qs } = await scan(page);
  expect(qs).toHaveLength(10);
  expect(qs.filter(q => q.answered)).toHaveLength(4);
  expect(qs.filter(q => !q.answered)).toHaveLength(6);
  // Attempting to overwrite manual question #1 must be rejected.
  const res = await call(page, 'fill_questions', { answers: [{ id: 1, text: 'timpa' }, { id: 2, text: 'ok' }] });
  expect(res.verified).toEqual([2]);
});
