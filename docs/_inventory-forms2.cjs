const fs=require('fs'),path=require('path');
const files=[
'apps/sp/src/views/AgentsPanel.vue','apps/sp/src/views/PromotersPanel.vue','apps/sp/src/views/PartnerInvoicesView.vue','apps/sp/src/views/PartnerStaffView.vue','apps/sp/src/views/PartnerTicketsView.vue','apps/sp/src/views/PartnerRouteView.vue','apps/sp/src/views/PartnerProfilePanel.vue','apps/sp/src/views/biz/PartnerProfilePanel.vue','apps/sp/src/views/TicketCreateForm.vue','apps/sp/src/views/TicketReplyForm.vue','apps/sp/src/views/MerchantActionForm.vue',
'apps/mch/src/views/MchInvoicesView.vue','apps/mch/src/views/MchProfileView.vue','apps/mch/src/views/MchStaffView.vue','apps/mch/src/views/MchStoresView.vue','apps/mch/src/views/MchTerminalsView.vue','apps/mch/src/views/MchTicketsView.vue','apps/mch/src/views/apps/AppListPanel.vue','apps/mch/src/views/apps/AppConfigPanel.vue','apps/mch/src/views/trade/RefundsView.vue','apps/mch/src/views/TicketCreateForm.vue',
'apps/dm/src/views/DmAppsView.vue','apps/dm/src/views/DmTradesView.vue','apps/dm/src/views/DmProfileView.vue'
];
for(const rel of files){
  const f='pay-web/'+rel; if(!fs.existsSync(f)){console.log('MISSING',rel);continue;}
  const lines=fs.readFileSync(f,'utf8').split(/\r?\n/);
  const tmpl=lines.findIndex(l=>/<template>/.test(l));
  const hits=[];
  for(let i=tmpl;i<lines.length;i++){
    if(/<form\b|<[A-Z][A-Za-z0-9]*(Form|Panel)\b/.test(lines[i]) && !/PayDataTable|PayQueryForm|PayModal/.test(lines[i])) hits.push(i);
  }
  console.log('\n=== '+rel+' (modal='+/<PayDrawer|<PayModal|<FormDrawer/.test(lines.join('\n'))+') ===');
  for(const i of hits.slice(0,4)){
    console.log('-- line '+(i+1));
    console.log(lines.slice(Math.max(tmpl,i-4), Math.min(lines.length,i+5)).join('\n').slice(0,900));
  }
}
