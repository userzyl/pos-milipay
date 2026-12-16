const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files);
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const lines=t.split(/\r?\n/);
  for(let i=0;i<lines.length;i++){
    const l=lines[i];
    const m=l.match(/<([A-Z][A-Za-z0-9]*(Form|Create|Edit|Apply|Reply))\b/);
    if(m){
      console.log(f.replace(/\\/g,'/').replace('pay-web/apps/','')+':'+(i+1)+': '+l.trim().slice(0,140));
    }
  }
}
