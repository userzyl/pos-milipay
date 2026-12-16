const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name);if(f.isDirectory()){if(['node_modules','dist'].includes(f.name))continue;walk(p,out);}else if(p.endsWith('.vue'))out.push(p);}}
let files=[]; walk('pay-web/apps/op/src',files);
let fixed=[];
for(const p of files){
 let raw=fs.readFileSync(p,'utf8'); const crlf=raw.includes('\r\n'); let t=crlf?raw.replace(/\r\n/g,'\n'):raw;
 const re=/import\s*\{([^}]*)\}\s*from\s*'@pos-web\/ui'/g;
 let changed=false;
 t=t.replace(re,(all,inner)=>{
   if(!inner.includes('PayModal')) return all;
   if(!inner.includes('\n')) return all; // single line ok unless syntax broken
   const lines=inner.split('\n');
   // lines[0] part before first newline: "DictText," usually; last line may be empty/indent
   // rebuild entries: split by commas/newlines
   const entries=[];
   for(const line of lines){
     for(const part of line.split(',')){
       const e=part.trim();
       if(e) entries.push(e);
     }
   }
   // dedupe
   const uniq=[...new Set(entries)];
   const out='\n  '+uniq.join(',\n  ')+'\n';
   changed=true;
   return `import {${out}} from '@pos-web/ui'`;
 });
 if(changed){fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);fixed.push(p.replace(/\\/g,'/'));}
}
console.log(fixed.join('\n'));
