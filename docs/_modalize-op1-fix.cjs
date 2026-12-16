const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
// fix duplicate closing div in 3 div-wrapped panels
for(const f of ['apps/op/src/views/risk/RiskListsPanel.vue','apps/op/src/views/finance/SettlePayoutPanel.vue','apps/op/src/views/govern/GovernConfigPanel.vue']){
 rw(f,t=>{
   // remove the extra closing div immediately before </PayModal>: pattern "    </div>\n\n      </div>\n    </PayModal>" etc
   t=t.replace(/(\n\s*<\/div>\s*\n)\s*<\/div>\s*\n(\s*)<\/PayModal>/, '$1$2</PayModal>');
   return t;
 });
}
// IntegrationParamCard add import
rw('apps/op/src/views/channel/integration/IntegrationParamCard.vue', t=>{
 if(!/from '@pos-web\/ui'/.test(t)){
   t=t.replace("import { describeRequestError } from '@pos-web/shared'", "import { describeRequestError } from '@pos-web/shared'\nimport { PayModal } from '@pos-web/ui'");
 }
 return t;
});
// RouteRuleListPanel wrap
rw('apps/op/src/views/route/RouteRuleListPanel.vue', t=>{
 const old=`    <RouteRuleForm
      v-if="showForm"
      :key="editing?.rule_no ?? 'new'"
      :initial="editing"
      :saving="saving"
      @submit="save"
      @cancel="showForm = false"
    />`;
 const neu=`    <PayModal
      :open="showForm"
      :title="editing ? '编辑路由规则' : '新建路由规则'"
      width="xl"
      @close="showForm = false"
    >
      <RouteRuleForm
        :key="editing?.rule_no ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="save"
        @cancel="showForm = false"
      />
    </PayModal>`;
 if(!t.includes(old)) console.log('STILL MISS RouteRuleForm'); else t=t.replace(old,neu);
 return t;
});
console.log('fixes done');
