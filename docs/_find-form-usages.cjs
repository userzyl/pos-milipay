const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files);
const forms=files.filter(f=>/Form$|Form\.vue$/.test(path.basename(f,'.vue')) || /(Form|Create|Edit|Apply|Reply)/.test(path.basename(f,'.vue')));
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const lines=t.split(/\r?\n/);
  for(let i=0;i<lines.length;i++){
    const l=lines[i];
    // form component usage
    const m=l.match(/<([A-Z][A-Za-z0-9]*Form|[A-Z][A-Za-z0-9]*Panel)\b/);
    if(m && /v-if=/.test(l)){
      console.log('COMP', f.replace(/\\/g,'/').replace('pay-web/apps/',''), ':'+(i+1), l.trim().slice(0,150));
    }
    // inline form tag with v-if
    if(/<form\b/.test(l) && /v-if|=/.test(l)){
      // only report if file lacks modal or line seems inline near end
      console.log('FORM', f.replace(/\\/g,'/').replace('pay-web/apps/',''), ':'+(i+1), l.trim().slice(0,150));
    }
  }
}
