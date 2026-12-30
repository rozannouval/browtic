const {chromium}=require('playwright-core'),assert=require('node:assert/strict'),fs=require('fs'),path=require('path');
(async()=>{
const browser=await chromium.launch({executablePath:process.env.BROWSER_PATH||'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true,args:['--no-first-run','--disable-background-networking']});
try{
const page=await browser.newPage({viewport:{width:393,height:820},deviceScaleFactor:1.5});
page.setDefaultTimeout(3500);
const errors=[];page.on('pageerror',e=>errors.push(e.message));
await page.route('**/*',async r=>{const f=path.basename(new URL(r.request().url()).pathname);if(!fs.existsSync('src/main/assets/'+f))return r.abort();return r.fulfill({path:'src/main/assets/'+f})});
await page.addInitScript(()=>{window.events=[];window.Native={send:m=>window.events.push(JSON.parse(m))}});
await page.goto('https://ui.invalid/index.html');
await page.evaluate(()=>{
window.st={tabs:[{id:1,title:'Tab baru',url:'',group:''}],current:1,p:{engine:'Google',theme:'Sistem',watch:true,history:true,safe:true,fill:true,zoom:100,limit:10,steps:3},busy:'',dark:true,incognito:false,account:'',history:[],bookmarks:[],reports:[],models:[]};
paint(st)});
await page.evaluate(()=>document.fonts.ready);
const click=async a=>page.locator('[data-go="'+a+'"]:visible').last().click();
const shot=async n=>{await page.waitForTimeout(400);await page.screenshot({path:'../'+n+'.png'})};
await shot('Beranda');
await click('ai');await page.fill('#query','buka situs');await page.press('#query','Enter');
assert(await page.evaluate(()=>events.some(e=>e.action==='prompt'&&e.value==='buka situs')));
await page.evaluate(()=>{st.dark=false;paint(st);document.activeElement.blur()});await shot('Terang');
await click('menu');await click('settings');await page.fill('#filter','mesin');assert.equal(await page.locator('.searchable:visible').count(),1);await page.fill('#filter','');await click('agent');await shot('Agentic');
await click('model:');await page.fill('#modelId','custom');await page.fill('#key','TEST');await click('saveModel');assert(await page.evaluate(()=>events.some(x=>x.action==='saveModel')));
await page.evaluate(()=>{close();st.dark=true;st.tabs[0].url='https://example.org/';st.tabs[0].title='Example';paint(st)});
await click('menu');await shot('Menu');await click('solve');assert(await page.evaluate(()=>events.some(x=>x.action==='solve')));
for(let width of [320,393,560]){
 await page.setViewportSize({width,height:700});
 for(let name of ['tabs','agent','model','engine','history','settings','privacy','about','look','notify','account','services','autofill','clear','bookmarks','group','drafts']){
 const fits=await page.evaluate(n=>{show(n,true);let el=document.querySelector('.panel');return el.scrollWidth<=el.clientWidth+1&&!el.innerHTML.includes('>undefined<')},name);
 assert(fits,name+' overflow or icon missing at '+width)
 }}
await page.setViewportSize({width:393,height:820});
await page.evaluate(()=>{close();st.tabs[0].url='';st.tabs[0].title='Tab baru';st.dark=true;st.incognito=false;paint(st)});
await page.fill('#query','example.com');await page.press('#query','Enter');
assert(await page.evaluate(()=>events.some(e=>e.action==='navigate'&&e.value==='example.com')));
await click('tabs');await click('new');assert(await page.evaluate(()=>events.some(e=>e.action==='new')));
await page.evaluate(()=>{st.busy='Membaca halaman';paint(st)});
assert(await page.locator('#rail').isVisible());await click('stop');
assert(await page.evaluate(()=>events.some(e=>e.action==='stop')));
await page.evaluate(()=>{st.busy='';st.incognito=true;paint(st)});
assert(await page.locator('html').evaluate(x=>x.classList.contains('private')));
assert.deepEqual(errors,[]);console.log('PASS UI actions, settings, menu, AI, 3 widths');
}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})