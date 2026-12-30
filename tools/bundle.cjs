const fs=require('fs'),vm=require('vm');
const base='src/main/assets/';
const names='house plus ellipsis-vertical search sparkle sparkles mic hat-glasses user-round circle-user-round history trash-2 download bookmark bookmarks settings arrow-left arrow-right rotate-cw x check chevron-right square-plus layers folder-plus folder clock-3 shield-check lock-keyhole key-round bell palette info globe pen-line copy share-2 star scan-text brain-circuit bot list-checks circle-stop circle-help moon sun monitor zap eye eye-off pencil external-link file-text check-check audio-lines refresh-cw circle-plus square-pen bookmark-plus tabs square-stack icons loader-circle corner-down-left arrow-up-right arrow-up shrink panel-top close square-mouse-pointer message-circle github code-xml notebook-pen library-big search-check link unlink swatch-book fingerprint shield-ellipsis panels-top-left badge-check hard-drive-download book-open waypoints cloud settings-2 compass send-horizontal mail triangle-alert user-round-check chrome'.split(' ');
const icons={};
for(let name of names){
 let file='node_modules/lucide-react/dist/esm/icons/'+name+'.js';
 if(!fs.existsSync(file))continue;
 let m=fs.readFileSync(file,'utf8').match(/const __iconNode = (\[[\s\S]*?\]);/);
 if(!m)continue;
 icons[name]=vm.runInNewContext(m[1]).map(([tag,{key,...attrs}])=>'<'+tag+' '+Object.keys(attrs).map(k=>k+'="'+attrs[k]+'"').join(' ')+'/>').join('')
}
fs.writeFileSync(base+'icons.js','const paths='+JSON.stringify(icons)+';');
fs.copyFileSync('node_modules/@fontsource-variable/inter/files/inter-latin-wght-normal.woff2',base+'inter.woff2');
for(let pkg of ['lucide-react','@fontsource-variable/inter'])fs.copyFileSync('node_modules/'+pkg+'/LICENSE',base+pkg.split('/').pop()+'.txt');
console.log('unavailable:',names.filter(n=>!icons[n]));
