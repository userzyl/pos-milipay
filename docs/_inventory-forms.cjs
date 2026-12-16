const fs=require('fs'),path=require('path');
const files=[
'apps/op/src/views/channel/ChannelCapabilityPanel.vue','apps/op/src/views/channel/ChannelCategoryPanel.vue','apps/op/src/views/channel/ChannelStatusMapPanel.vue','apps/op/src/views/channel/ChannelWindowPanel.vue',
'apps/op/src/views/channel/CredentialsView.vue','apps/op/src/views/channel/integration/IntegrationParamCard.vue','apps/op/src/views/channel/allocation/AllocationMerchantPanel.vue',
'apps/op/src/views/finance/ProfitsView.vue','apps/op/src/views/finance/SettlePayoutPanel.vue','apps/op/src/views/finance/settle/SettleGeneratePanel.vue','apps/op/src/views/finance/SettleGuaranteePanel.vue','apps/op/src/views/finance/SettleReconPanel.vue','apps/op/src/views/finance/SettleSplitPanel.vue',
'apps/op/src/views/govern/GovernConfigPanel.vue','apps/op/src/views/govern/JobDefinitionsView.vue','apps/op/src/views/govern/ExportsView.vue','apps/op/src/views/govern/MenusPanel.vue',
'apps/op/src/views/govern/accounts/AccountRowOps.vue','apps/op/src/views/risk/RiskListsPanel.vue','apps/op/src/views/route/RouteDegradePanel.vue','apps/op/src/views/route/RouteWeightPanel.vue','apps/op/src/views/route/RouteRuleListPanel.vue','apps/op/src/views/route/RouteDecisionPanel.vue',
'apps/op/src/views/merchant/ApplymentsPanel.vue','apps/op/src/views/saas/PlansView.vue','apps/op/src/views/saas/PlanForm.vue'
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
    console.log(lines.slice(Math.max(tmpl,i-3), Math.min(lines.length,i+5)).join('\n').slice(0,900));
  }
}
