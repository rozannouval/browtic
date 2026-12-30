const {chromium}=require('playwright-core'),assert=require('node:assert/strict'),fs=require('fs');
(async()=>{
const browser=await chromium.launch({executablePath:process.env.BROWSER_PATH||'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true,args:['--no-first-run','--disable-background-networking']});
try{
 const page=await browser.newPage();
 const script=fs.readFileSync('src/main/assets/questions.js','utf8');
 const invoke=(mode,expected=[],answers=[])=>page.evaluate('('+script+')('+JSON.stringify(mode)+','+JSON.stringify(expected)+','+JSON.stringify(answers)+')');
 await page.route('**/*',r=>r.fulfill({path:'src/main/assets/'+(r.request().url().endsWith('=2')?'two':'one')+'.html'}));
 await page.goto('https://demo.invalid/?page=1');
 await page.evaluate(()=>{document.body.insertAdjacentHTML('beforeend','<a href="?page=3&submit=1">Submit</a><a href="/finish?page=4">Berikutnya</a><a href="https://example.com/?page=5">Lainnya</a>')});
 const first=await invoke('scan');
 assert.deepEqual(first.links,['https://demo.invalid/?page=2']);assert.deepEqual(first.qs[0].options,['Osaka','Tokyo']);
 assert.equal((await invoke('fill',first.qs,[{id:1,choices:[2]}])).filled,1);
 assert.equal(await page.locator('input').last().isChecked(),true);
 assert.equal((await invoke('fill',first.qs,[{id:1,choices:[1]}])).filled,0);
 await page.goto(first.links[0]);
 const second=await invoke('scan');
 assert.equal(second.qs[0].type,'text');
 assert.equal((await invoke('fill',second.qs,[{id:1,text:'36'}])).filled,1);
 assert.equal(await page.locator('input').inputValue(),'36');
 await page.evaluate(()=>{document.body.innerHTML='<form><fieldset>A?<input type="text"></fieldset><fieldset>B?<select><option value="">Pilih</option><option>Java</option></select></fieldset><fieldset>C?<label><input type="checkbox">1</label><label><input type="checkbox">2</label></fieldset><button type="submit">Kirim</button></form>';window.mutations=[];for(let e of ['click','input','change','submit'])document.addEventListener(e,()=>mutations.push(e))});
 const data=await invoke('scan');
 await page.evaluate(()=>document.querySelector('fieldset').firstChild.textContent='D?');
 assert.equal((await invoke('fill',data.qs,[{id:1,text:'a'},{id:2,choices:[2]},{id:3,choices:[1,2]}])).filled,2);
 assert.equal(await page.locator('select').inputValue(),'Java');
 assert.deepEqual(await page.evaluate(()=>mutations),[]);
 await page.evaluate(()=>document.body.insertAdjacentHTML('afterbegin','<div class="g-recaptcha"></div>'));
 assert.match((await invoke('scan')).error,/verifikasi/);
 console.log('PASS two documents, safe links, no overwrite, changed question, select, checkboxes, zero clicks or submit events, verification stop');
}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})