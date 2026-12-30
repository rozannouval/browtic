const {chromium}=require('playwright-core'),path=require('path'),fs=require('fs');
(async()=>{
const browser=await chromium.launch({executablePath:process.env.BROWSER_PATH||'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true,args:['--no-first-run','--disable-background-networking']});
try{
const page=await browser.newPage({viewport:{width:1275,height:822},deviceScaleFactor:1.25});
await page.route('**/*',async r=>{
 const f=path.basename(new URL(r.request().url()).pathname);
 if(f==='preview')return r.fulfill({contentType:'text/html',body:'<style>body{margin:0;display:flex;gap:24px;padding:24px;background:#d9cfe7}iframe{width:393px;height:774px;border:none;border-radius:29px;background:#faf7ff;box-shadow:0 6px 18px #23123819}</style>'+[1,2,3].map(i=>'<iframe src="/index.html#'+i+'"></iframe>').join('')});
 if(!fs.existsSync('src/main/assets/'+f))return r.abort();
 return r.fulfill({path:'src/main/assets/'+f})
});
await page.addInitScript(()=>{window.Native={send:()=>{}}});
await page.goto('https://ui.invalid/preview');
for(let f of page.frames().slice(1)){
 await f.evaluate(async()=>{
 const i=Number(location.hash.slice(1)),s={tabs:[{id:1,title:'Tab baru',url:i===2?'https://demo.invalid/?page=1':'',group:''}],current:1,p:{engine:'Google',theme:'Sistem',watch:true,history:true,safe:true,fill:true,zoom:100,limit:10,steps:3},busy:'',dark:i!==2,incognito:false,account:'',history:[],bookmarks:[],reports:[],models:[]};
 paint(s);if(i===2)show('menu');if(i===3)show('agent');await document.fonts.ready;
 })
}
await page.waitForTimeout(600);await page.screenshot({path:'../Browtic-0.2-preview.png'});
}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})