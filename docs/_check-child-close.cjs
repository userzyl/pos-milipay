const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files); walk('pay-web/packages',files);
const wrappers=[];
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  if(!/defineEmits[\s\S]{0,120}close/.test(t)) continue;
  if(!/<(PayDrawer|PayModal|FormDrawer)\b/.test(t)) continue;
  const name=path.basename(f,'.vue');
  wrappers.push({name, file:f.replace(/\\/g,'/')});
}
const misses=[];
for(const w of wrappers){
  for(const f of files){
    if(f.endsWith(w.name+'.vue')) continue;
    const t=fs.readFileSync(f,'utf8');
    const re=new RegExp('<'+w.name+'\\b[\\s\\S]*?>','g'); let m;
    while((m=re.exec(t))){
      const block=m[0];
      if(!/@close=/.test(block)){
        const line=t.slice(0,m.index).split('\n').length;
        misses.push(f.replace(/\\/g,'/').replace('pay-web/apps/','')+':'+line+' <'+w.name+'> '+block.replace(/\s+/g,' ').slice(0,160));
      }
    }
  }
}
console.log('wrapper components:', wrappers.length, 'usages missing @close:', misses.length);
misses.forEach(m=>console.log(m));
