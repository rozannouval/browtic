// Extract one document. The caller opens numbered links in separate tabs.
(function(mode, expected, answers) {
 const clean=s=>s.replace(/\s+/g," ").trim();
 const blocked=document.querySelector('input[type=password],iframe[src*="captcha"],.g-recaptcha,.h-captcha,.cf-turnstile,#challenge-form')||
    /verify you are human|verifikasi bahwa anda manusia|checking your browser|i am not a robot|saya bukan robot/i.test(document.body.innerText.slice(0,1000));
 if(blocked)return {error:'Selesaikan login atau verifikasi manusia sendiri, lalu ulangi tugas.'};
 if(mode==='read')return {text:document.body.innerText.slice(0,15000)};
 const selector='.que,.question,[data-question],fieldset,[role=listitem]';
 const controls='textarea,select,input:not([type]),input[type=text],input[type=radio],input[type=checkbox],input[type=number]';
 const candidates=Array.from(document.querySelectorAll(selector)).filter(b=>b.getClientRects().length&&b.querySelector(controls+', [role=radio], [role=checkbox]'));
 const blocks=candidates.filter(b=>!candidates.some(c=>c!==b&&c.contains(b)&&c.matches('.que,.question,[data-question]'))&&
    (b.matches('.que,.question,[data-question]')||!candidates.some(c=>c!==b&&b.contains(c))));
 function inspect(block,i){
   const clone=block.cloneNode(true);
   clone.querySelectorAll('script,style,input,textarea,select,button,[hidden],.feedback,.accesshide').forEach(x=>x.remove());
   const question=clean(clone.textContent);
   const fields=Array.from(block.querySelectorAll(controls));
   let type='review',options=[];
   if(fields.length&&fields.every(f=>f.type==='radio'||f.type==='checkbox')){
     type=fields.every(f=>f.type==='radio')?'radio':'multi';
     options=fields.map(f=>clean(f.labels?.[0]?.innerText||f.getAttribute('aria-label')||f.parentElement.innerText));
   }else if(fields.length===1){
     let f=fields[0];
     if(f.tagName==='SELECT'&&!f.multiple){type='select';options=Array.from(f.options,o=>clean(o.text))}
     else if(['textarea','text','number'].includes(f.type))type='text';
   }
   if(!question||block.querySelector('img,video,canvas,.mathjax,math')||fields.some(f=>f.disabled||f.readOnly||f.autocomplete&&f.autocomplete!=='off')||options.some(o=>!o)||new Set(options).size!==options.length)type='review';
   return {data:{id:i+1,question,type,options},fields};
 }
 const rows=blocks.map(inspect),qs=rows.map(r=>r.data);
 if(mode==='fill'){
    let filled=0;
    for(let i=0;i<rows.length;i++){
      const {data:q,fields}=rows[i],old=expected[i];
      if(!old||q.question!==old.question||q.type!==old.type||JSON.stringify(q.options)!==JSON.stringify(old.options)||q.type==='review')continue;
      const a=answers.find(x=>x.id===q.id);
      if(!a||a.skip||!fields.length)continue;
      const f=fields[0];
      if(q.type==='text'){
         if(f.value||typeof a.text!=='string'||!a.text.trim()||a.text.length>2000||f.maxLength>=0&&a.text.length>f.maxLength)continue;
         f.value=a.text;
         if(!f.validity.valid||!f.value){f.value='';continue}
      }else{
         const pick=a.choices;
         if(!Array.isArray(pick)||!pick.length||!pick.every(n=>Number.isInteger(n)&&n>0&&n<=q.options.length))continue;
         if(q.type!=='multi'&&pick.length!==1)continue;
         if(q.type==='select'){
           const target=f.options[pick[0]-1];
           if(f.value||target.disabled||!target.value)continue;
           f.selectedIndex=pick[0]-1;
         }else{
           if(fields.some(z=>z.checked))continue;
           if(q.type==='radio'&&fields.some(z=>!z.name||z.name!==f.name||Array.from(document.getElementsByName(z.name)).some(other=>!fields.includes(other))))continue;
           for(const n of pick)fields[n-1].checked=true;
         }
      }
      filled++;
    }
    return {filled,total:rows.length};
 }
 const links=[],base=new URL(location.href);
 const keys=['page','p','halaman'];
 const rest=u=>{let params=new URLSearchParams(u.search);keys.forEach(k=>params.delete(k));params.sort();return params.toString()};
 if(!/submit|finish|delete|logout|confirm|kirim|selesai/i.test(base.pathname+rest(base))){
  for(const link of document.querySelectorAll('a[href]')){
   let u;try{u=new URL(link.href)}catch{continue}
   if(u.origin!==base.origin||u.username||u.password||u.pathname!==base.pathname||rest(u)!==rest(base)||u.hash||link.hasAttribute('download')||/submit|finish|kirim|selesai/i.test(link.textContent))continue;
   const arr=[...u.searchParams].filter(([k])=>keys.includes(k));
   if(arr.length!==1||!/^\d{1,5}$/.test(arr[0][1]))continue;
   if(u.href!==base.href&&!links.includes(u.href))links.push(u.href);
  }
 }
 const manual=!links.length&&Array.from(document.querySelectorAll('button,input[type=submit],a')).some(x=>/next|berikut|selanjutnya/i.test(x.value||x.textContent));
 return {qs,links:links.slice(0,30),manual};
})
