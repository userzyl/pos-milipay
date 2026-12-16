const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files);
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const i=t.indexOf('<FormDrawer');
  if(i<0) continue;
  const line=t.slice(0,i).split('\n').length;
  const block=t.slice(i, t.indexOf('>', i)+1).replace(/\s+/g,' ');
  console.log(f.replace(/\\/g,'/').replace('pay-web/apps/','')+':'+line+' '+block.slice(0,240));
}
