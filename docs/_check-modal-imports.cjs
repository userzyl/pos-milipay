const fs=require('fs');
const files=['apps/op/src/views/channel/ChannelCapabilityPanel.vue','apps/op/src/views/channel/ChannelCategoryPanel.vue','apps/op/src/views/channel/ChannelStatusMapPanel.vue','apps/op/src/views/channel/ChannelWindowPanel.vue','apps/op/src/views/route/RouteDegradePanel.vue','apps/op/src/views/route/RouteWeightPanel.vue','apps/op/src/views/risk/RiskListsPanel.vue','apps/op/src/views/finance/SettlePayoutPanel.vue','apps/op/src/views/govern/GovernConfigPanel.vue','apps/op/src/views/finance/settle/SettleGeneratePanel.vue','apps/op/src/views/finance/ProfitsView.vue','apps/op/src/views/channel/CredentialsView.vue','apps/op/src/views/channel/integration/IntegrationParamCard.vue','apps/op/src/views/saas/PlansView.vue','apps/op/src/views/route/RouteRuleListPanel.vue'];
for(const f of files){
 const t=fs.readFileSync('pay-web/'+f,'utf8');
 const hasUse=/<PayModal/.test(t); const importM=t.match(/import\s*\{[^}]*PayModal[^}]*\}\s*from\s*'@pos-web\/ui'/);
 console.log(f, 'use='+hasUse, 'import='+!!importM, 'fromUi='+/from '@pos-web\/ui'/.test(t));
}
