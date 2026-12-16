const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files);
const hits=[];
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const close=t.lastIndexOf('</template>');
  if(close<0) continue;
  const body=t.slice(0,close);
  const idx=body.lastIndexOf('</PayDataTable>');
  if(idx<0) continue;
  let tail=body.slice(idx+15);
  // remove dialogs / drawers / modals / transitions / export task components
  tail=tail.replace(/<!--[\s\S]*?-->/g,'');
  // naive: strip blocks starting with known modal-ish component tags to their closing tag
  const modalTags=['FormDrawer','PayDrawer','PayModal','PayExportTask','DmCreateWizard','MchCreatePanel','DmEditPanel','DmDeactivatePanel','DmCloseSection','FormDrawer'];
  for(const tag of modalTags){
    const re=new RegExp('<'+tag+'[\\s\\S]*?<\\/'+tag+'>','g');
    tail=tail.replace(re,'');
  }
  const cleaned=tail.replace(/\s+/g,' ').trim();
  if(cleaned.length>20) hits.push(f.replace(/\\/g,'/')+' :: '+cleaned.slice(0,140));
}
console.log('files with content after table:', hits.length);
hits.slice(0,40).forEach(h=>console.log(h));
