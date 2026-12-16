const fs=require('fs');
function ensureImport(file){
  let t=fs.readFileSync(file,'utf8');
  if(/statusLabel/.test(t.slice(0, t.indexOf('</script>')))) return;
  const m=t.match(/import\s*\{([^}]*)\}\s*from\s*'@pos-web\/shared'/);
  if(m){ t=t.replace(m[0], "import { "+m[1].trim().replace(/,$/,'')+", statusLabel } from '@pos-web/shared'"); }
  else { t=t.replace(/<script setup lang="ts">\r?\n/, "<script setup lang=\"ts\">\nimport { statusLabel } from '@pos-web/shared'\n"); }
  fs.writeFileSync(file,t);
}
function rep(file, pairs){
  let t=fs.readFileSync(file,'utf8'); let miss=[];
  for(const [a,b] of pairs){ if(!t.includes(a)) miss.push(a.slice(0,40)); else t=t.split(a).join(b); }
  fs.writeFileSync(file,t); if(miss.length) console.log('MISS',file,miss);
}
// 1) AllocationMerchantPanel source status
ensureImport('pay-web/apps/op/src/views/channel/allocation/AllocationMerchantPanel.vue');
rep('pay-web/apps/op/src/views/channel/allocation/AllocationMerchantPanel.vue', [
  ["<span class=\"sources__status\">{{ item.status }}</span>", "<span class=\"sources__status\">{{ statusLabel('sourceStatus', item.status) }}</span>"]
]);
// 2) PartnerQualificationsView
{
  const f='pay-web/apps/sp/src/views/PartnerQualificationsView.vue';
  ensureImport(f);
  rep(f, [
    ["<td>{{ row.qual_type }}</td>", "<td>{{ statusLabel('qualificationType', row.qual_type) }}</td>"],
    ["<td>{{ row.status }}</td>", "<td>{{ qualStatusLabel(row.status) }}</td>"]
  ]);
  let t=fs.readFileSync(f,'utf8');
  if(!t.includes('function qualStatusLabel')){
    t=t.replace(/<\/script>/, `\n/** 资质状态码 → 中文（未知码不直接外露）。 */\nconst QUAL_STATUS_LABEL: Readonly<Record<string, string>> = {\n  VALID: '有效',\n  EXPIRING: '即将到期',\n  EXPIRED: '已过期',\n  PENDING: '待审核',\n  APPROVED: '已通过',\n  REJECTED: '已驳回',\n  ACTIVE: '有效',\n  DISABLED: '已停用'\n}\nfunction qualStatusLabel(code: string): string {\n  return QUAL_STATUS_LABEL[code] ?? '未知状态'\n}\n</script>`);
    fs.writeFileSync(f,t);
  }
}
// 3) PartnerStaffView
{
  const f='pay-web/apps/sp/src/views/PartnerStaffView.vue';
  ensureImport(f);
  rep(f, [
    ["<td>{{ row.roles.join('、') || '—' }}</td>", "<td>{{ row.roles.map((role) => statusLabel('roleCode', role)).join('、') || '—' }}</td>"],
    ["<td>{{ row.status }}</td>", "<td>{{ statusLabel('enableStatus', row.status) }}</td>"]
  ]);
}
console.log('ok');
