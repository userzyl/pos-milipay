const fs=require('fs');
// 1) channel.ts: append PAY_STATUS / CHANGE_TYPE
{
  const f='pay-web/packages/shared/src/dict/channel.ts';
  let t=fs.readFileSync(f,'utf8');
  if(!t.includes('export const PAY_STATUS')){
    t += `\n\n/**\n * 支付单状态（平台统一状态）。\n * 上游渠道原始码（SUCCESS / TRADE_SUCCESS / 0000 等）先经状态映射表收敛到这一组。\n */\nexport const PAY_STATUS: Dict = [\n  entry('SUCCESS', '支付成功', 'success'),\n  entry('PAYING', '支付中', 'processing'),\n  entry('PROCESSING', '处理中', 'processing'),\n  entry('UNKNOWN', '结果未知', 'warning', '渠道未返回明确结果，须查单收敛'),\n  entry('FAILED', '支付失败', 'error'),\n  entry('CLOSED', '已关闭', 'default'),\n  entry('REFUNDED', '已退款', 'default')\n]\n\n/** 商户变更类型（主体 / 结算账户 / 费率 / 门店）。 */\nexport const CHANGE_TYPE: Dict = [\n  entry('SUBJECT', '主体信息变更', 'default'),\n  entry('SETTLE_ACCOUNT', '结算账户变更', 'default'),\n  entry('RATE', '费率变更', 'default'),\n  entry('STORE', '门店变更', 'default')\n]\n`;
    fs.writeFileSync(f,t);
  }
}
// 2) index.ts: import + registry
{
  const f='pay-web/packages/shared/src/dict/index.ts';
  let t=fs.readFileSync(f,'utf8');
  if(!t.includes('CHANGE_TYPE,')){
    t=t.replace("  CHANNEL_STATUS,\n  CHANNEL_TYPE,", "  CHANGE_TYPE,\n  CHANNEL_STATUS,\n  CHANNEL_TYPE,");
  }
  if(!t.includes('  PAY_STATUS,') && t.includes('  ROUTE_DECISION,')) {
    t=t.replace("  ROUTE_DECISION,", "  PAY_STATUS,\n  ROUTE_DECISION,");
  }
  if(!t.includes("  payStatus: PAY_STATUS,") && t.includes("  routeDecision: ROUTE_DECISION,")) {
    t=t.replace("  routeDecision: ROUTE_DECISION,", "  payStatus: PAY_STATUS,\n  changeType: CHANGE_TYPE,\n  routeDecision: ROUTE_DECISION,");
  }
  fs.writeFileSync(f,t);
}
// 3) organization.ts: add MCH_ADMIN alias entries
{
  const f='pay-web/packages/shared/src/dict/organization.ts';
  let t=fs.readFileSync(f,'utf8');
  if(!t.includes("entry('MCH_ADMIN'")){
    t=t.replace("  entry('R_MCH_VIEWER', '商户查看者', 'default', '只读交易与账单')", "  entry('R_MCH_VIEWER', '商户查看者', 'default', '只读交易与账单'),\n  entry('MCH_ADMIN', '商户管理员', 'default', '同 R_MCH_ADMIN，接口短码'),\n  entry('MCH_VIEWER', '商户查看者', 'default', '同 R_MCH_VIEWER，接口短码')");
    fs.writeFileSync(f,t);
  }
}
// 4) option labels
function patch(file, pairs){
  let t=fs.readFileSync(file,'utf8'); let miss=[];
  for(const [a,b] of pairs){ if(!t.includes(a)) miss.push(a.slice(0,50)); else t=t.split(a).join(b); }
  fs.writeFileSync(file,t);
  if(miss.length) console.log('MISS', file, miss);
}
const sharedImport = (t)=>t.includes("from '@pos-web/shared'") ? t : t;
// import helper: insert statusLabel into existing @pos-web/shared import or add new line after vue import
function ensureStatusLabel(file){
  let t=fs.readFileSync(file,'utf8');
  if(/import\s*\{[^}]*\bstatusLabel\b[^}]*\}\s*from\s*'@pos-web\/shared'/.test(t)) return;
  const m=t.match(/import\s*\{([^}]*)\}\s*from\s*'@pos-web\/shared'/);
  if(m){
    t=t.replace(m[0], "import { "+m[1].trim().replace(/,$/,'')+", statusLabel } from '@pos-web/shared'");
  } else {
    t=t.replace(/(<script setup lang="ts">\n)/, "$1import { statusLabel } from '@pos-web/shared'\n");
  }
  fs.writeFileSync(file,t);
}
for(const f of ['pay-web/apps/mch/src/views/MchProfileView.vue','pay-web/apps/sp/src/views/MerchantActionForm.vue']){
  ensureStatusLabel(f);
  patch(f, [[`<option v-for="item in CHANGE_TYPES" :key="item" :value="item">{{ item }}</option>`, `<option v-for="item in CHANGE_TYPES" :key="item" :value="item">{{ statusLabel('changeType', item) }}</option>`]]);
}
for(const f of ['pay-web/apps/mch/src/views/MchStaffCreateForm.vue','pay-web/apps/mch/src/views/MchStaffView.vue']){
  ensureStatusLabel(f);
  patch(f, [[`<option v-for="item in ROLE_OPTIONS" :key="item" :value="item">{{ item }}</option>`, `<option v-for="item in ROLE_OPTIONS" :key="item" :value="item">{{ statusLabel('roleCode', item) }}</option>`]]);
}
ensureStatusLabel('pay-web/apps/op/src/views/channel/edit/ChannelEditForm.vue');
patch('pay-web/apps/op/src/views/channel/edit/ChannelEditForm.vue', [[`<option v-for="item in STATUS_OPTIONS" :key="item" :value="item">{{ item }}</option>`, `<option v-for="item in STATUS_OPTIONS" :key="item" :value="item">{{ statusLabel('channelStatus', item) }}</option>`]]);
ensureStatusLabel('pay-web/apps/op/src/views/channel/ChannelStatusMapPanel.vue');
patch('pay-web/apps/op/src/views/channel/ChannelStatusMapPanel.vue', [[`<option v-for="item in PLATFORM_STATUSES" :key="item" :value="item">{{ item }}</option>`, `<option v-for="item in PLATFORM_STATUSES" :key="item" :value="item">{{ statusLabel('payStatus', item) }}</option>`]]);
console.log('done');
