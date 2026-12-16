const fs=require('fs'),path=require('path');
const roots=['pay-web/apps','pay-web/packages'];
const ENUM=/\b(ENABLED|DISABLED|ACTIVE|ONLINE|OFFLINE|MAINTAIN|SUCCESS|FAILED|PENDING|RUNNING|PLANNED|FINISHED|UNKNOWN|PROCESSING|CLOSED|INIT|PAYING|SUSPENDED|WARNING|EFFECTIVE|TRIAL|APPROVED|REJECTED|CANCELLED|CANCELED|REFUNDED|PAID|UNPAID|OVERDUE|DRAFT|EXPIRED|REVOKED|BOUND|UNBOUND|SIGNED|UNSIGNED|NORMAL|FROZEN|DONE|ERROR|OK|YES|NO)\b/;
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()){if(f.name==='node_modules'||f.name==='dist')continue; walk(p,out);} else if(p.endsWith('.vue')) out.push(p);}}
let files=[]; roots.forEach(r=>walk(r,files));
const hits=[];
for(const f of files){
  const t=fs.readFileSync(f,'utf8');
  const tpl=t.slice(t.indexOf('<template>'), t.lastIndexOf('</template>')+11);
  if(!tpl) continue;
  // strip comments, tags, attributes: look at text nodes and mustache outputs
  const body=tpl.replace(/<!--[\s\S]*?-->/g,'').replace(/<[^>]+>/g,' ');
  const lineNo = (s)=>t.slice(0,s).split('\n').length;
  const re=/[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+|\b(?:ENABLED|DISABLED|ACTIVE|ONLINE|OFFLINE|MAINTAIN|SUCCESS|FAILED|PENDING|RUNNING|PLANNED|FINISHED|UNKNOWN|PROCESSING|CLOSED|PAYING|SUSPENDED|WARNING|EFFECTIVE|TRIAL|APPROVED|REJECTED|CANCELLED|CANCELED|REFUNDED|PAID|UNPAID|OVERDUE|DRAFT|EXPIRED|REVOKED|BOUND|UNBOUND|SIGNED|UNSIGNED|FROZEN)\b/g;
  let m; const found=new Set();
  while((m=re.exec(body))){ const v=m[0]; const idx=tpl.indexOf(v); 
    // ignore data-raw-code / cell-raw contexts roughly
    const ctx=body.slice(Math.max(0,m.index-60),m.index+60);
    if(found.has(v)) continue;
    // skip common non-enum technical tokens
    if(['HTTP','HTTPS','JSON','CSV','XLSX','UTF','API','ID','URL','UUID','JSONB','RSA2','MD5','SM2','SM3','SHA256','ISO','UTC','CNY','MCC','SLA','AppID','AppId'].includes(v)) continue;
    found.add(v); hits.push({file:f.replace(/\\/g,'/'), value:v, ctx:ctx.replace(/\s+/g,' ').trim().slice(0,120)});
  }
}
const byFile={}; for(const h of hits){ byFile[h.file]=(byFile[h.file]||0)+1; }
console.log('files with raw English enum tokens:', Object.keys(byFile).length, 'total hits:', hits.length);
const top=Object.entries(byFile).sort((a,b)=>b[1]-a[1]).slice(0,30);
for(const [f,n] of top) console.log(n, f);
fs.writeFileSync('docs/_english-audit.json', JSON.stringify(hits,null,2));
