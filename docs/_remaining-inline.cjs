const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name);if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue;walk(p,out);}else if(p.endsWith('.vue'))out.push(p);}}
let files=[];walk('pay-web/apps',files);
for(const f of files){
 const t=fs.readFileSync(f,'utf8');
 if(!/<form\b/.test(t)) continue;
 const hasModal=/<PayDrawer|<PayModal|<FormDrawer/.test(t);
 if(!hasModal){
   console.log(f.replace(/\\/g,'/').replace('pay-web/apps/',''));
 }
}
