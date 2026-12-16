const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files); walk('pay-web/packages',files);
const tags=['FormDrawer','PayDrawer','PayModal'];
let bad=[];
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  for(const tag of tags){
    const re=new RegExp('<'+tag+'\\b[\\s\\S]*?>','g');
    let m;
    while((m=re.exec(t))){
      const block=m[0];
      if(!/@close=|v-model:open|:on-close|@cancel=/.test(block)){
        const line=t.slice(0,m.index).split('\n').length;
        bad.push(f.replace(/\\/g,'/')+':'+line+' <'+tag+'> '+block.replace(/\s+/g,' ').slice(0,140));
      }
    }
  }
}
console.log('tags missing close handler:', bad.length);
bad.forEach(b=>console.log(b));
