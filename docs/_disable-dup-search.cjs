const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(f.name==='node_modules'||f.name==='dist')continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; walk('pay-web/apps',files); walk('pay-web/packages',files);
let changed=[];
for(const f of files){
  let t=fs.readFileSync(f,'utf8');
  if(!t.includes('<PayDataTable') ) continue;
  // 仅处理已自带查询区的页面：避免出现两个搜索框
  if(!/<PayQueryForm\b/.test(t)) continue;
  const next=t.replace(/<PayDataTable\b(?![^>]*:searchable=)/g, '<PayDataTable\n      :searchable="false"');
  if(next!==t){ fs.writeFileSync(f,next); changed.push(f.replace(/\\/g,'/')); }
}
console.log('patched files:', changed.length);
console.log(changed.join('\n'));
