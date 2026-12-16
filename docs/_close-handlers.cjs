const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files);
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const re=/@close="([^"]+)"/g; let m;
  while((m=re.exec(t))){
    const h=m[1].trim();
    if(/^[a-zA-Z_$][\w$]*\s*=\s*false$/.test(h) || /^[\w$.]+\s*=\s*false$/.test(h) || /^close[A-Z]/.test(h) || /=>/.test(h) || /^emit\(/.test(h) || /^onClose/.test(h)) continue;
    const line=t.slice(0,m.index).split('\n').length;
    console.log(f.replace(/\\/g,'/').replace('pay-web/apps/','')+':'+line+' @close="'+h+'"');
  }
}
