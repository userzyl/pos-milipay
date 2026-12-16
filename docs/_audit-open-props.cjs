const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files); walk('pay-web/packages',files);
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const hasOpenProp=/\bopen\s*[?]?\s*:\s*boolean/.test(t);
  if(!hasOpenProp) continue;
  const hasCloseEmit=/defineEmits[\s\S]{0,160}\bclose\b/.test(t);
  const hasUpdateOpen=/update:open/.test(t);
  if(!hasCloseEmit) console.log('NO close emit:', f.replace(/\\/g,'/'), 'update:open='+hasUpdateOpen);
  if(/v-model:open/.test(t)) console.log('v-model:open inside', f.replace(/\\/g,'/'));
}
