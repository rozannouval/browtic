'use strict';
const $=x=>document.getElementById(x), esc=x=>String(x??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const send=(action,data={})=>Native.send(JSON.stringify({action,...data}));
let s,p,t,ai=false,screen='',trail=[],timer,editing='',lastTab,results=[],editingDraft;
const icon=(n)=>'<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">'+paths[n]+'</svg>';
const cmd=(a)=>' data-go="'+esc(a)+'" ';
function btn(a,n,title,cls=''){return '<button class="icon '+cls+'" aria-label="'+esc(title)+'" '+cmd(a)+'>'+icon(n)+'</button>'}
const action=(a,txt,n='',cls='')=>'<button class="action '+cls+'" '+cmd(a)+'>'+(n?icon(n):'')+esc(txt)+'</button>';
function row(a,n,txt,sub='',end='',cls=''){return '<button class="row '+cls+'" '+cmd(a)+'>'+icon(n)+'<span class="grow">'+esc(txt)+(sub?'<small>'+esc(sub)+'</small>':'')+'</span>'+end+'</button>'}
const tip=txt=>'<p class="tip">'+esc(txt)+'</p>', group=html=>'<div class="group">'+html+'</div>';
const toggle=(k,n,title,sub='')=>row('flip:'+k,n,title,sub,'<span class="check '+(p[k]?'on':'')+'"></span>');
const field=(id,label,value='',hint='',type='text')=>'<label>'+esc(label)+'<input class="field" id="'+id+'" type="'+type+'" autocomplete="off" spellcheck="false" placeholder="'+esc(hint)+'" value="'+esc(value)+'"></label>';
const select=(id,title,values,current)=>'<label>'+esc(title)+'<select id="'+id+'">'+values.map(([v,l])=>'<option value="'+esc(v)+'" '+(v===current?'selected':'')+'>'+esc(l)+'</option>').join('')+'</select></label>';
const engines=['Google','DuckDuckGo','Bing','Brave','Ecosia','Startpage','Kustom'];
const providers={
 'Gemini':'https://generativelanguage.googleapis.com/v1beta/openai/chat/completions',
 'OpenAI':'https://api.openai.com/v1/chat/completions',
 'OpenRouter':'https://openrouter.ai/api/v1/chat/completions',
 'Groq':'https://api.groq.com/openai/v1/chat/completions',
 'Mistral':'https://api.mistral.ai/v1/chat/completions',
 'Kustom':''
};
const sections=[
 ['account','circle-user-round','Akun Google'],['services','cloud','Layanan Google'],['engine','search','Mesin telusur'],['privacy','shield-check','Privasi dan keamanan'],['default','globe','Browser default'],['autofill','key-round','Isi otomatis dan sandi'],['notify','bell','Notifikasi'],['look','palette','Tampilan'],['agent','sparkles','Agentic AI'],['about','info','Tentang Browtic']];
const titles={settings:'Setelan',tabs:'Tab terbuka',history:'Histori',bookmarks:'Bookmark',group:'Tambahkan tab ke grup',clear:'Hapus data penjelajahan',model:'Model AI',drafts:'Hasil AI',edit:'Tinjau jawaban',plan:'Rencana AI',...Object.fromEntries(sections.map(a=>[a[0],a[2]]))};
const sites=[['Gemini','https://gemini.google.com','<svg viewBox="0 0 32 32"><defs><linearGradient id="g" x2="1" y2="1"><stop stop-color="#f66159"/><stop offset=".33" stop-color="#ffbc38"/><stop offset=".6" stop-color="#478aff"/><stop offset="1" stop-color="#ac65ff"/></linearGradient></defs><path fill="url(#g)" d="M16 0Q18 14 32 16Q18 18 16 32Q14 18 0 16Q14 14 16 0"/></svg>'],
 ['ChatGPT','https://chatgpt.com',icon('message-circle'),'green'],['GitHub','https://github.com',icon('github')],['YouTube','https://www.youtube.com','<svg viewBox="0 0 24 24"><rect x="1" y="5" width="22" height="14" rx="5" fill="#ff2340"/><path fill="white" d="M10 8.5v7l6-3.5z"/></svg>'],['Wikipedia','https://id.wikipedia.org','<b style="font:24px Georgia">W</b>'],['Demo soal','https://demo.invalid/?page=1',icon('list-checks'),'blue']];
function toast(msg){$('toast').textContent=msg;clearTimeout(timer);timer=setTimeout(()=>$('toast').textContent='',3700)}
function paint(v){
 s=v;p=s.p;t=s.tabs.find(x=>x.id===s.current);if(!t)return;
 const changed=lastTab!==t.id;if(changed){ai=false;lastTab=t.id}
 document.documentElement.className=[s.dark?'dark':'',s.incognito?'private':'',p.reduce?'reduced':''].join(' ');
 const home=!t.url;
 const base=$('base'),focus=document.activeElement?.id==='query',value=changed?'':$('query')?.value||'';
 const aiBtn=btn('ai','sparkles','Mode AI',s.busy?'working':ai?'aiOn':'');
 const avatar='<button class="icon" data-go="account" aria-label="Profil"><span class="avatar">'+(s.account?esc(s.account[0].toUpperCase()):icon('user-round'))+'</span></button>';
 const bar='<div class="bar">'+btn('home','house','Beranda')+(home?'<div class="grow"></div>'+(s.incognito?icon('hat-glasses'):avatar):
 '<div class="pill"><button data-go="address" class="grow">'+icon(s.incognito?'hat-glasses':'lock-keyhole')+'<span class="ell">'+esc(t.url.replace(/^https:\/\//,''))+'</span></button>'+aiBtn+'</div>')+
 btn('new','plus','Tab baru')+'<button class="icon" data-go="tabs" aria-label="Tab terbuka"><span class="counter">'+s.tabs.length+'</span></button>'+btn('menu','ellipsis-vertical','Menu')+'</div>'+(s.busy?'<div id="rail"></div>':'');
 base.className=home?'home':'';
 let html=bar;
 if(home){
 const engine=p.engine==='Kustom'?'Browtic':p.engine;
 const links=(s.incognito?[]:s.bookmarks.slice(0,6)).map((x,i)=>[x.title,x.url,icon('bookmark'),'','bookmark:'+i]).concat(sites);
 html+='<main class="center"><div class="brand '+(engine==='Google'?'google':'')+'">'+(s.incognito?icon('hat-glasses')+'Samaran':esc(engine))+'</div>'+
 searchBox('query',value)+'<div class="duo">'+action('ai',ai?'AI aktif':'Mode AI','sparkles',ai?'aiOn':'')+action(s.incognito?'normal':'private',s.incognito?'Tab biasa':'Samaran',s.incognito?'globe':'hat-glasses')+'</div>'+
 '<div class="tiles">'+links.map(([title,url,logo,cls,a])=>'<button class="tile" '+cmd(a||'site:'+url)+'><span class="logo '+(cls||'')+'">'+logo+'</span><span class="ell">'+esc(title)+'</span></button>').join('')+'</div>'+
 (s.incognito?tip('Histori tidak disimpan. Tutup semua tab samaran untuk mengakhiri sesi. Situs dan jaringan tetap bisa melihat aktivitas Anda.'):'')+
 (s.busy?task():'')+'</main>';
 }
 if(base.dataset.html!==html){
 base.dataset.html=html;base.innerHTML=html;
 if(focus&&home&&!changed)$('query').focus();
 }
 if(screen&& !['address','model','edit','group','engine','clear'].includes(screen)&&!document.activeElement?.matches('input,select,textarea'))render(true);
 layout();
}
function task(){return '<div class="flex task"><span class="spin">'+icon('sparkles')+'</span><span class="grow">'+esc(s.busy)+'</span>'+btn('stop','circle-stop','Hentikan')+'</div>'}
function searchBox(id,value){return '<div class="search">'+btn('ai','sparkles','Aktifkan instruksi AI',ai?'aiOn':'')+'<input type="text" enterkeyhint="go" spellcheck="false" autocomplete="off" id="'+id+'" placeholder="'+esc(ai?'Beri instruksi kepada AI':'Telusuri '+(p.engine==='Kustom'?'web':p.engine)+' atau ketik URL')+'" value="'+esc(value)+'">'+btn('voice','mic','Penelusuran suara','voice')+btn('enter','arrow-up','Buka','send primary')+'</div>'}
function layout(){send('layout',{expanded:!!screen||!t.url,panel:!!screen,secure:screen==='model'})}
function close(){screen='';trail=[];$('overlay').hidden=true;$('overlay').innerHTML='';layout()}
function show(name,replace=false){
 if(screen&&!replace&&screen!=='menu')trail.push(screen);
 screen=name;layout();render();
}
function back(){if(!screen)return send('back');if(trail.length)show(trail.pop(),true);else close()}
function render(keep=false){
 const o=$('overlay'),scroll=o.firstChild?.scrollTop||0;
 o.hidden=false;
 if(screen==='menu'){
 const web=!!t.url;
 o.innerHTML='<div class="sheet"><div class="flex">'+btn('back','arrow-left','Kembali')+btn('forward','arrow-right','Maju')+btn('reload','rotate-cw','Muat ulang')+btn('mark','star','Simpan bookmark')+btn('share','share-2','Bagikan')+'</div><hr>'+
 row('new','plus','Tab baru')+row('private','hat-glasses','Tab samaran baru')+row('group','folder-plus','Tambahkan tab ke grup')+'<hr>'+
 row('agentPrompt','sparkles','Agentic AI','','','active')+(web?row('solve','list-checks','Kerjakan soal')+row('read','scan-text','Ringkas halaman'):'')+
 row('drafts','notebook-pen','Hasil AI',s.busy||'',s.reports.length?String(s.reports.length):'')+'<hr>'+
 row('history','history','Histori')+row('clear','trash-2','Hapus data penjelajahan')+row('downloads','download','Download')+row('bookmarks','bookmark','Bookmark')+row('settings','settings','Setelan')+'</div>';
 }else{
 const head='<div class="head">'+btn('up','arrow-left','Kembali')+'<h1>'+esc(titles[screen]||'')+'</h1>'+(screen==='tabs'?btn('new','plus','Tab baru'):btn('dismiss','x','Tutup'))+'</div>';
 o.innerHTML='<div class="panel"><div class="inner">'+head+content()+'</div></div>';
 }
 if(keep){o.firstChild.scrollTop=scroll;o.firstChild.style.animation='none'}
 if(screen==='address')setTimeout(()=>{const input=$('url');if(input){input.focus();input.select()}},30);
}
function content(){
 switch(screen){
 case 'address':return searchBox('url',ai?'':t.url)+'<div class="duo">'+action('ai',ai?'AI aktif':'Mode AI','sparkles',ai?'aiOn':'')+action('enter',ai?'Jalankan':'Buka','arrow-up-right')+'</div>'+
 (ai?tip('Contoh instruksi: buka GitHub dan dokumentasi Android di tab terpisah. Untuk halaman ini, ketik “ringkas” atau “kerjakan soal”.'):group(s.history.slice(0,6).map((r,i)=>row('history:'+i,'history',r.title)).join('')))+(s.busy?task():'');
 case 'tabs':return '<div class="duo">'+action('normal','Biasa','globe',s.incognito?'':'aiOn')+action('private','Samaran','hat-glasses',s.incognito?'aiOn':'')+'</div>'+
 [...new Set(s.tabs.map(x=>x.group))].map(g=>'<h3>'+esc(g||'Tanpa grup')+'</h3><div class="grid">'+s.tabs.filter(x=>x.group===g).map(x=>'<div class="tab '+(x.id===t.id?'here':'')+'"><div class="flex"><span class="grow ell">'+esc(x.title)+'</span>'+btn('remove:'+x.id,'x','Tutup tab')+'</div><button class="preview" '+cmd('select:'+x.id)+'><span class="logo">'+(x.url?esc(x.url.replace(/^https:\/\/(www\.)?/,'')[0]?.toUpperCase()):icon('house'))+'</span><small class="ell">'+esc(x.url.split('/')[2]||'Tab baru')+'</small></button></div>').join('')+'</div>').join('');
 case 'group':return field('name','Nama grup',t.group,'Misalnya Kuliah')+action('setGroup','Simpan','check','primary')+group([...new Set(s.tabs.map(x=>x.group).filter(Boolean))].map(g=>row('groupName:'+g,'folder',g)).join(''))+tip('Kosongkan nama grup untuk melepaskan tab.');
 case 'bookmarks':case 'history':{
 const history=screen==='history',items=history?s.history:s.bookmarks;
 return (history?action('clear','Hapus data','trash-2'):action('mark','Bookmark halaman ini','bookmark-plus'))+
 (items.length?'<input class="field" id="filter" placeholder="Telusuri '+titles[screen].toLowerCase()+'">'+group(items.map((r,i)=>'<div class="flex searchable">'+row((history?'history:':'bookmark:')+i,history?'history':'bookmark',r.title,(history?new Date(r.time).toLocaleString('id-ID')+' · ':'')+r.url,'','grow')+btn((history?'forget:':'unmark:')+i,'x','Hapus')+'</div>').join('')):tip(s.incognito?'Tidak tersedia dalam sesi samaran.':'Belum ada item di sini.'))}
 case 'settings':return '<input type="search" id="filter" class="field" placeholder="Telusuri setelan">'+group(sections.map(([a,n,title])=>row(a,n,title,({engine:p.engine,account:s.account||'Pilih akun perangkat',look:p.theme,agent:'Model, API key, tugas & cadangan'})[a],icon('chevron-right'),'searchable')).join(''));
 case 'account':return group(row('choose','circle-user-round',s.account||'Pilih akun Google','Gunakan akun yang ada di perangkat')+(s.account?row('logout','unlink','Lepaskan profil'):''))
 +tip('Pilihan akun memisahkan histori dan bookmark lokal. Cookie situs tetap digunakan bersama di tab biasa. Tidak menyinkronkan data Chrome atau masuk otomatis ke situs.');
 case 'services':return group(row('site:https://myaccount.google.com/','user-round','Kelola Akun Google')+row('site:https://myactivity.google.com/','history','Aktivitas Google')+row('site:https://www.google.com/safesearch','shield-check','SafeSearch')+row('site:https://passwords.google.com/','key-round','Pengelola Sandi Google'))+tip('Layanan web ini memakai sesi login situs masing-masing.');
 case 'engine':return group(engines.map(e=>row('engine:'+e,'search',e,'',e===p.engine?icon('check'):'',e===p.engine?'active':'')).join(''))+field('template','URL mesin telusur kustom',p.template,'https://contoh.id/cari?q=%s')+action('template','Gunakan URL kustom','check','primary')+tip('Gunakan HTTPS dan %s sebagai penanda kata kunci.');
 case 'privacy':return group(toggle('history','history','Simpan histori')+(p.history?toggle('restore','layers','Pulihkan tab dan grup','Buka kembali URL saat aplikasi dimulai. Isian formulir tidak disimpan.'):'')+toggle('cookies','globe','Cookie pihak ketiga')+toggle('js','code-xml','JavaScript','Diperlukan untuk banyak situs dan tugas soal')+toggle('safe','shield-check','Safe Browsing')+row('clear','trash-2','Hapus data penjelajahan'))+tip('Browtic hanya membuka halaman HTTPS. Setelan berlaku pada tab di sesi ini dan kunjungan selanjutnya.');
 case 'clear':return tip('Semua rentang waktu. Menghapus histori juga mematikan pemulihan tab.')+group([['hist','Histori profil ini'],['cache','Cache situs'],['cookie','Cookie dan penyimpanan web'],['draft','Hasil AI']].map(([k,v])=>'<label class="row"><input type="checkbox" id="'+k+'" '+(k==='hist'?'checked':'')+'>'+v+'</label>').join(''))+tip('Menghapus data situs akan menutup semua tab di sesi ini dan dapat mengeluarkan akun situs.')+action('erase','Hapus data','trash-2','primary');
 case 'default':return tip('Tentukan aplikasi yang membuka tautan dari aplikasi lain.')+action('defaultApp','Pilih browser default','external-link','primary');
 case 'autofill':return group(toggle('fill','key-round','Isi otomatis Android')+row('passwords','lock-keyhole','Layanan isi otomatis Android')+row('site:https://passwords.google.com/','external-link','Pengelola Sandi Google'))+tip('Kredensial dikelola penyedia isi otomatis perangkat. Isi otomatis dinonaktifkan di tab samaran.');
 case 'notify':return group(toggle('notify','bell','Tugas AI selesai')+row('notifications','settings','Setelan notifikasi Android'))+tip('Notifikasi tugas tidak memuat isi halaman atau jawaban.');
 case 'look':return group(['Sistem','Terang','Gelap'].map((e,i)=>row('theme:'+e,['monitor','sun','moon'][i],e,'',e===p.theme?icon('check'):'',e===p.theme?'active':'')).join(''))+group(toggle('reduce','shrink','Kurangi animasi'))+select('zoom','Ukuran teks situs',[80,90,100,110,125,150,175,200].map(v=>[v,v+'%']),p.zoom);
 case 'about':return '<h2>Browtic 0.2.0</h2>'+tip('Android System WebView · Material 3')+group(row('site:https://demo.invalid/?page=1','list-checks','Coba dua halaman soal','Demo lokal tanpa API key')+row('license','file-text','Lisensi Inter dan Lucide'));
 case 'agent':{
 if(s.incognito)return tip('AI dinonaktifkan dalam mode samaran. Kelola model dari tab biasa.');
 const options=[['','Tidak dipilih'],...s.models.map(m=>[m.id,m.name+' · '+m.model])];
 return (s.busy?task():'')+group(toggle('watch','eye','Tampilkan proses AI','Beralih ke tab yang dibuka agen')+toggle('auto','waypoints','Buka rencana otomatis','Tanpa konfirmasi untuk beranda situs HTTPS. Tautan lain tetap ditinjau.')+toggle('write','square-pen','Isi jawaban di situs','Hanya kolom kosong yang cocok. Situs dapat menyimpan perubahan secara otomatis.'))+
 '<h3>Model dan API key</h3>'+group(s.models.map(m=>row('model:'+m.id,'bot',m.name,m.model,icon('pencil'))).join('')+row('model:','circle-plus','Tambah model','','','active'))+
 ['Navigasi','Baca halaman','Kerjakan soal'].map((title,i)=>'<h3>'+title+'</h3>'+select('role'+i,'Utama',options,p['role'+i])+select('backup'+i,'Cadangan',options,p['backup'+i])).join('')+
 select('limit','Batas halaman soal',[1,3,5,10,15,25].map(n=>[n,n+' halaman']),p.limit)+select('steps','Batas tab per instruksi',[1,2,3,4,5].map(n=>[n,n+' tab']),p.steps)+tip('Satu tugas aktif. Cadangan dapat menerima data yang sama ketika kuota habis atau layanan gagal. Gunakan hanya pada situs yang mengizinkan AI.');
 }
 case 'model':{
 const m=s.models.find(m=>m.id===editing)||{},provider=Object.keys(providers).find(k=>providers[k]===m.url)||(editing?'Kustom':'Gemini');
 return select('provider','Penyedia',Object.keys(providers).map(k=>[k,k]),provider)+field('endpoint','Endpoint Chat Completions',m.url||providers[provider],'https://…/v1/chat/completions','url')+
 field('nickname','Nama tampilan',m.name,'Misalnya Flash cepat')+field('modelId','ID model',m.model,'ID dari penyedia')+field('key','API key','',editing?'Kosongkan untuk mempertahankan':'Masukkan kunci','password')+
 tip('Kunci disimpan terenkripsi di perangkat dan dikirim langsung ke endpoint ini. Jika mengganti endpoint, masukkan kunci baru.')+
 '<div class="duo">'+action('saveModel','Simpan','check','primary')+(editing?action('deleteModel','Hapus','trash-2','danger'):'')+'</div>'}
 case 'drafts':return (s.plan?.length&&!s.busy?action('plan','Tinjau rencana tab','waypoints','primary'):'')+(s.busy?task():'')+(s.reports.length?s.reports.map((r,i)=>'<div class="result"><h3>'+esc(r.title)+'</h3><p>'+esc(r.text)+'</p><div class="duo">'+action('edit:'+i,'Tinjau','pencil')+action('copy:'+i,'Salin','copy')+'</div></div>').join('')+action('clearReports','Hapus hasil','trash-2'):tip('Hasil tugas akan muncul di sini selama sesi ini.'));
 case 'edit':return tip(s.reports[editingDraft]?.title)+'<textarea id="answer" rows="12">'+esc(s.reports[editingDraft]?.text)+'</textarea>'+action('saveDraft','Simpan catatan','check','primary')+tip('Perubahan catatan tidak dikirim ke situs.');
 case 'plan':return tip('Periksa alamat yang disarankan model sebelum dibuka.')+group(s.plan.map(u=>row('inspect','globe',u)).join(''))+action('approve','Buka tab','check','primary');
 }
 return '';
}
function pref(k,v){p[k]=v;send('pref',{key:k,value:v})}
function enter(){
 let x=$('url')||$('query'),q=x?.value.trim();if(!q)return;
 x.value='';close();send(ai?'prompt':'navigate',{value:q});ai=false;
}
function speech(q){let input=$('url')||$('query');if(input){input.value=q;input.focus()}}
function go(a){
 const i=a.indexOf(':'),k=i<0?a:a.slice(0,i),arg=i<0?'':a.slice(i+1);
 const value=id=>$(id).value.trim();
 if(k==='ai'){
 if(s.busy)return show('drafts');
 if(s.incognito)return toast('Mode AI tidak aktif di tab samaran');
 ai=!ai;
 if(screen==='address'){let old=value('url');render();$('url').value=old===t.url?'':old;$('url').focus()}
 else if(t.url)show('address');else {paint(s);$('query').focus()}return;
 }
 if(k==='inspect')return;
 if(k==='agentPrompt'){if(s.incognito)return toast('Gunakan tab biasa untuk AI');ai=true;return show('address')}
 if(k==='address'){ai=false;return show('address')}
 if(k==='dismiss')return close();
 if(k==='up')return back();
 if(k==='enter')return enter();
 if(k==='voice')return send('voice');
 if(k==='flip'){pref(arg,!p[arg]);return}
 if(k==='theme')return pref(k,arg);
 if(k==='engine'&&arg){if(arg==='Kustom')return $('template').focus();pref('engine',arg);return back()}
 if(k==='template'){
 const u=value('template');
 try{if(!u.startsWith('https://')||!u.includes('%s')||new URL(u).username)throw Error()}catch{return toast('Masukkan URL HTTPS dengan %s')}
 pref('template',u);pref('engine','Kustom');return back()
 }
 if(k==='model'){editing=arg;return show('model')}
 if(k==='saveModel'){
 let model=value('modelId'),name=value('nickname')||model,url=value('endpoint'),key=value('key');
 try{const u=new URL(url);if(u.protocol!=='https:'||u.username||u.password||u.search||u.hash||!model||(!key&&s.models.find(m=>m.id===editing)?.url!==url))throw Error()}catch{return toast('Periksa endpoint HTTPS, ID model, dan API key')}
 send('saveModel',{id:editing,name,url,model,key});return;
 }
 if(k==='deleteModel')return send(k,{id:editing});
 if(k==='edit'){editingDraft=Number(arg);return show('edit')}
 if(k==='saveDraft'){send(k,{index:editingDraft,text:value('answer')});return back()}
 if(k==='erase'){let selected=['hist','cookie','cache','draft'].filter(id=>$(id).checked);if(!selected.length)return toast('Pilih data terlebih dahulu');send(k,{selected});return}
 if(k==='setGroup'||k==='groupName'){send('group',{value:k==='setGroup'?value('name'):arg});return show('tabs',true)}
 if(k==='site'||k==='history'&&arg||k==='bookmark'){
 let url=k==='site'?arg:(k==='history'?s.history:s.bookmarks)[+arg].url;close();send('navigate',{value:url});return
 }
 if(k==='remove'||k==='unmark'||k==='forget'||k==='copy')return send(k,{index:Number(arg)});
 if(k==='normal'&&!s.incognito||k==='private'&&s.incognito&&screen==='tabs')return;
 if(k==='menu'||titles[k])return show(k);
 if(!['choose','logout','notifications','passwords','defaultApp','license','clearReports','stop'].includes(k))close();
 send(k,{index:Number(arg)});
}
document.addEventListener('click',e=>{
 let b=e.target.closest('[data-go]');if(b)go(b.dataset.go);
 else if(e.target===$('overlay'))close()
});
document.addEventListener('keydown',e=>{if(e.key==='Enter'&&['query','url'].includes(e.target.id)){e.preventDefault();enter()}});
document.addEventListener('input',e=>{if(e.target.id==='filter')document.querySelectorAll('.searchable').forEach(x=>x.style.display=x.textContent.toLowerCase().includes(e.target.value.toLowerCase())?'':'none')});
document.addEventListener('change',e=>{let id=e.target.id;if(id==='provider'){$('endpoint').value=providers[e.target.value];$('key').value=''}else if(e.target.tagName==='SELECT')pref(id,['limit','steps','zoom'].includes(id)?Number(e.target.value):e.target.value)});
send('ready');
