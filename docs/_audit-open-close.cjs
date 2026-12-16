const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(/\.(vue|ts)$/.test(p)) out.push(p);}}
let files=[]; walk('pay-web/apps',files); walk('pay-web/packages',files);
const comps=['PayDrawer','PayModal','FormDrawer','ConfirmDialog'];
for(const f of files){
  if(!f.endsWith('.vue')) continue;
  const t=fs.readFileSync(f,'utf8');
  for(const tag of comps){
    const re=new RegExp('<'+tag+'\\b[\\s\\S]*?>','g'); let m;
    while((m=re.exec(t))){
      const b=m[0];
      const openM=b.match(/(?::open|v-model:open)="([^"]+)"/);
      const closeM=b.match(/@close="([^"]+)"/);
      const line=t.slice(0,m.index).split('\n').length;
      if(openM && /^v-model:open=/.test(openM[0])) console.log('V-MODEL', f.replace(/\\/g,'/'), ':'+line, tag, b.replace(/\s+/g,' ').slice(0,180));
      else if(openM && closeM){
        const op=openM[1].trim().replace(/\.value$/,''), cl=closeM[1].trim();
        const base=op.split(/[.\[?]/)[0];
        if(!new RegExp('\\b'+base.replace(/[$]/g,'\\$')+'\\b').test(cl)){
          console.log('MISMATCH?', f.replace(/\\/g,'/'), ':'+line, tag, 'open='+openM[1], 'close='+closeM[1]);
        }
      } else if(openM && !closeM) console.log('NO-CLOSE', f.replace(/\\/g,'/'), ':'+line, tag, b.replace(/\s+/g,' ').slice(0,160));
    }
  }
}
