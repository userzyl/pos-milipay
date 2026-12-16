const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files);
for(const f of files){
  const lines=fs.readFileSync(f,'utf8').split(/\r?\n/);
  lines.forEach((l,i)=>{
    if(/emit\('page-change'|@page-change="\(|setRefundPage|setAbnormalPage|const pageSize = ref|pageSize = \d+|@page-change="setPage"/.test(l)){
      console.log(f.replace(/\\/g,'/').replace('pay-web/apps/','')+':'+(i+1)+': '+l.trim());
    }
  });
}
