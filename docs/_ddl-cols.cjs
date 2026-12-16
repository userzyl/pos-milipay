const fs=require('fs'),path=require('path');
function walk(d,out){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name); if(f.isDirectory()) walk(p,out); else if(p.endsWith('.sql')) out.push(p);}}
let files=[]; walk('db/flyway',files);
const tables=['settle_order','recon_diff','mch_profile','applyment','source','channel','approval_order','sp_profile','source_credential'];
const want=/^\s*`(id|status|apply_status|adapter_ready|adapter_impl|net|gross|deadline_at|expire_at|source_no|channel_code|mch_no|sp_no|tenant_id|created_at|biz_type|review_status|sign_status|role_code|permission_code|parent_code|end|visible)`/;
for(const t of tables){
  for(const f of files){
    const t2=fs.readFileSync(f,'utf8');
    const i=t2.indexOf('CREATE TABLE `'+t+'`');
    if(i<0) continue;
    const chunk=t2.slice(i, i+4500);
    const cols=[], seen=new Set();
    for(const line of chunk.split('\n')){
      const m=line.match(/^\s*`([a-z0-9_]+)`/);
      if(m && !seen.has(m[1])){ seen.add(m[1]); cols.push(m[1]); }
    }
    console.log(t+': '+cols.join(', '));
    break;
  }
}
const pc=fs.readFileSync('pay-shared/pay-contracts/src/main/java/com/pay/milipay/contracts/identity/PermissionCodes.java','utf8');
console.log('WORKBENCH perms:', (pc.match(/"[a-z.]*workbench[a-z.]*"/g)||[]).join(','));
