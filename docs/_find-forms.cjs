const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files); walk('pay-web/packages',files);
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const hasForm=/<form\b/.test(t);
  if(!hasForm) continue;
  const lines=t.split(/\r?\n/);
  // find form tags that are not inside PayDrawer/PayModal/PayQueryForm
  const starts=[]; lines.forEach((l,i)=>{ if(/<form\b/.test(l)) starts.push(i+1); });
  // detect modal tags presence
  const hasModal=/<(PayDrawer|PayModal|PayModal|FormDrawer|CrudPage)[\s>]/.test(t);
  console.log(f.replace(/\\/g,'/').replace('pay-web/',''), 'formLines='+starts.join(','), 'hasModal='+hasModal);
}
