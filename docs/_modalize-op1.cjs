const fs=require('fs');
function rw(file, fn){
  const p='pay-web/'+file; let raw=fs.readFileSync(p,'utf8'); const crlf=raw.includes('\r\n'); let t=crlf?raw.replace(/\r\n/g,'\n'):raw;
  const before=t; t=fn(t);
  if(t===before) console.log('NOCHANGE',file);
  fs.writeFileSync(p, crlf?t.replace(/\n/g,'\r\n'):t);
}
function addUi(t, name){
  if(new RegExp('\\b'+name+'\\b').test(t.split('\n').find(l=>l.includes("from '@pos-web/ui'"))||'')) return t;
  // handle multi-line import { ... } from '@pos-web/ui'
  const re=/import\s*\{([\s\S]*?)\}\s*from\s*'@pos-web\/ui'/;
  const m=t.match(re);
  if(m){ return t.replace(re, (all, inner)=>all.replace(inner, inner.replace(/\s*$/, '')+'\n  '+name+',\n') ); }
  // single line const from? fallback
  return t;
}
function addUiImport(t,name){
  const re=/import\s*\{([^}]*)\}\s*from\s*'@pos-web\/ui'/;
  const m=t.match(re);
  if(!m) { console.log('NO UI IMPORT'); return t; }
  const inner=m[1];
  if(new RegExp('(^|[,\\s])'+name+'([,\\s]|$)').test(inner)) return t;
  if(inner.includes('\n')){
    const replaced=m[0].replace(/\}\s*from/, '  '+name+',\n} from');
    return t.replace(m[0], replaced);
  }
  return t.replace(m[0], m[0].replace(inner, inner.replace(/,\s*$/,'')+', '+name+', '));
}
function wrapForm(file, opts){
  rw(file, t=>{
    t=addUiImport(t,'PayModal');
    const openTag=opts.openTag;
    if(!t.includes(openTag)){console.log('MISS openTag',file,openTag);return t;}
    t=t.replace(openTag, `    <PayModal\n      :open="${opts.open}"\n      ${opts.titleAttr||'title="'+opts.title+'"'}\n      width="lg"\n      @close="${opts.close}"\n    >\n      ${opts.formTag}`);
    if(opts.closeTag==='</form>'){
      const i=t.lastIndexOf('</form>');
      if(i<0){console.log('MISS /form',file);return t;}
      t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
    } else {
      const i=t.lastIndexOf(opts.closeTag);
      if(i<0){console.log('MISS close',file,opts.closeTag);return t;}
      t=t.slice(0,i)+opts.closeTag+'\n    </PayModal>'+t.slice(i+opts.closeTag.length);
    }
    return t;
  });
}
// PlansView
rw('apps/op/src/views/saas/PlansView.vue', t=>{
  t=addUiImport(t,'PayModal');
  const old=`    <PlanForm
      v-if="showForm"
      :key="editing?.plan_no ?? 'new'"
      :initial="editing"
      :saving="saving"
      @submit="save"
      @cancel="showForm = false"
    />`;
  const neu=`    <PayModal
      :open="showForm"
      :title="editing ? '编辑套餐' : '新建套餐'"
      subtitle="配置套餐额度、档位、价格与菜单权限范围"
      width="xl"
      @close="showForm = false"
    >
      <PlanForm
        :key="editing?.plan_no ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="save"
        @cancel="showForm = false"
      />
    </PayModal>`;
  if(!t.includes(old)) console.log('MISS PlansView form'); else t=t.replace(old,neu);
  return t;
});
// PlanForm remove header + add cancel
rw('apps/op/src/views/saas/PlanForm.vue', t=>{
  const header=`    <header class="plan-form__header">
      <h3>{{ initial ? '编辑套餐' : '新建套餐' }}</h3>
      <button type="button" class="link-button" @click="emit('cancel')">关闭</button>
    </header>
`;
  if(!t.includes(header)) console.log('MISS PlanForm header'); else t=t.replace(header,'');
  const actsOld=`    <div class="plan-form__actions">
      <button type="submit" class="primary-button" :disabled="saving">
        {{ saving ? '保存中' : '保存' }}
      </button>
    </div>`;
  const actsNew=`    <div class="plan-form__actions">
      <button type="button" class="button-ghost" :disabled="saving" @click="emit('cancel')">
        取消
      </button>
      <button type="submit" class="primary-button" :disabled="saving">
        {{ saving ? '保存中' : '保存' }}
      </button>
    </div>`;
  if(!t.includes(actsOld)) console.log('MISS PlanForm actions'); else t=t.replace(actsOld,actsNew);
  t=t.replace(`.plan-form {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}`, `.plan-form {
  padding: 0;
  margin: 0;
  background: transparent;
  border: 0;
}`);
  if(!t.includes('.button-ghost')){
    t=t.replace('</style>', `
.button-ghost {
  height: 34px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
</style>`);
  }
  return t;
});
// Channel panels
wrapForm('apps/op/src/views/channel/ChannelCapabilityPanel.vue', {openTag:'    <form v-if="showForm && canWrite" class="form-grid" @submit.prevent="save">', open:'showForm && canWrite', title:'渠道能力配置', close:'showForm = false', formTag:'<form class="form-grid" @submit.prevent="save">', closeTag:'</form>'});
wrapForm('apps/op/src/views/channel/ChannelCategoryPanel.vue', {openTag:'    <form v-if="showForm && canWrite" class="form-grid" @submit.prevent="save">', open:'showForm && canWrite', title:'行业类目配置', close:'showForm = false', formTag:'<form class="form-grid" @submit.prevent="save">', closeTag:'</form>'});
wrapForm('apps/op/src/views/channel/ChannelStatusMapPanel.vue', {openTag:'    <form v-if="showForm && canWrite" class="form-grid" @submit.prevent="save">', open:'showForm && canWrite', title:'状态映射配置', close:'showForm = false', formTag:'<form class="form-grid" @submit.prevent="save">', closeTag:'</form>'});
wrapForm('apps/op/src/views/channel/ChannelWindowPanel.vue', {openTag:'    <form v-if="showForm && canWrite" class="form-grid" @submit.prevent="save">', open:'showForm && canWrite', title:'维护窗口配置', close:'showForm = false', formTag:'<form class="form-grid" @submit.prevent="save">', closeTag:'</form>'});
wrapForm('apps/op/src/views/route/RouteDegradePanel.vue', {openTag:'    <form v-if="showForm && canDegrade" class="form-grid" @submit.prevent="save">', open:'showForm && canDegrade', title:'应急降级开关', close:'showForm = false', formTag:'<form class="form-grid" @submit.prevent="save">', closeTag:'</form>'});
wrapForm('apps/op/src/views/route/RouteWeightPanel.vue', {openTag:'    <form v-if="showForm && canWrite" class="form-grid" @submit.prevent="save">', open:'showForm && canWrite', title:'路由权重配置', close:'showForm = false', formTag:'<form class="form-grid" @submit.prevent="save">', closeTag:'</form>'});
// RiskListsPanel div form
rw('apps/op/src/views/risk/RiskListsPanel.vue', t=>{
  t=addUiImport(t,'PayModal');
  const start=t.indexOf('    <div v-if="showForm && canWrite" class="form-grid">');
  const endMark='    <PayDataTable';
  const end=t.indexOf(endMark, start);
  if(start<0||end<0){console.log('MISS RiskLists');return t;}
  const inner=t.slice(start+'    <div v-if="showForm && canWrite" class="form-grid">'.length, end);
  const block=`    <PayModal
      :open="showForm && canWrite"
      title="新增风险名单"
      width="md"
      @close="showForm = false"
    >
      <div class="form-grid">${inner}      </div>
    </PayModal>\n\n`;
  return t.slice(0,start)+block+t.slice(end);
});
// SettlePayoutPanel div form
rw('apps/op/src/views/finance/SettlePayoutPanel.vue', t=>{
  t=addUiImport(t,'PayModal');
  const start=t.indexOf('    <div v-if="showForm && canCreate" class="form-grid">');
  const endMark='    <p class="panel__note">';
  const end=t.indexOf(endMark, start);
  if(start<0||end<0){console.log('MISS SettlePayout');return t;}
  const inner=t.slice(start+'    <div v-if="showForm && canCreate" class="form-grid">'.length, end);
  const block=`    <PayModal
      :open="showForm && canCreate"
      title="新建划付单"
      width="md"
      @close="showForm = false"
    >
      <div class="form-grid">${inner}      </div>
    </PayModal>\n\n`;
  return t.slice(0,start)+block+t.slice(end);
});
// GovernConfigPanel div form
rw('apps/op/src/views/govern/GovernConfigPanel.vue', t=>{
  t=addUiImport(t,'PayModal');
  const start=t.indexOf('      <div v-if="showForm && canAnnWrite" class="form-grid">');
  const endMark='      <PayDataTable';
  const end=t.indexOf(endMark, start);
  if(start<0||end<0){console.log('MISS GovernConfig');return t;}
  const inner=t.slice(start+'      <div v-if="showForm && canAnnWrite" class="form-grid">'.length, end);
  const block=`      <PayModal
        :open="showForm && canAnnWrite"
        title="新建公告"
        width="md"
        @close="showForm = false"
      >
        <div class="form-grid">${inner}        </div>
      </PayModal>\n\n`;
  return t.slice(0,start)+block+t.slice(end);
});
// SettleGeneratePanel form wrap
rw('apps/op/src/views/finance/settle/SettleGeneratePanel.vue', t=>{
  t=addUiImport(t,'PayModal');
  const openTag='    <form v-if="open" class="gen__form" @submit.prevent="submit">';
  if(!t.includes(openTag)){console.log('MISS Gen form');return t;}
  t=t.replace(openTag, `    <PayModal
      :open="open"
      title="生成结算单"
      subtitle="生成前会校验对账完成度、最低结算额与冻结占用，任一项不通过即阻断并给出原因。"
      width="md"
      @close="open = false"
    >
      <form class="gen__form" @submit.prevent="submit">`);
  const i=t.lastIndexOf('</form>');
  t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
  return t;
});
// ProfitsView form wrap
rw('apps/op/src/views/finance/ProfitsView.vue', t=>{
  t=addUiImport(t,'PayModal');
  const openTag='    <form v-if="billTarget" class="form-grid" @submit.prevent="submitBill">';
  if(!t.includes(openTag)){console.log('MISS Profits form');return t;}
  t=t.replace(openTag, `    <PayModal
      :open="billTarget !== null"
      title="分润出账"
      width="md"
      @close="billTarget = null"
    >
      <form class="form-grid" @submit.prevent="submitBill">`);
  const i=t.lastIndexOf('</form>');
  t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
  return t;
});
// CredentialsView wrap CredentialForm
rw('apps/op/src/views/channel/CredentialsView.vue', t=>{
  t=addUiImport(t,'PayModal');
  const old=`      <CredentialForm
        v-if="showForm && canWrite"
        @done="onFormDone"
        @failed="(message) => (errorMessage = message)"
        @cancel="showForm = false"
      />`;
  const neu=`      <PayModal
        :open="showForm && canWrite"
        title="新增 / 轮换凭证"
        width="lg"
        @close="showForm = false"
      >
        <CredentialForm
          @done="onFormDone"
          @failed="(message) => (errorMessage = message)"
          @cancel="showForm = false"
        />
      </PayModal>`;
  if(!t.includes(old)) console.log('MISS CredentialForm'); else t=t.replace(old,neu);
  return t;
});
// IntegrationParamCard wrap IntegrationParamForm
rw('apps/op/src/views/channel/integration/IntegrationParamCard.vue', t=>{
  t=addUiImport(t,'PayModal');
  const old=`    <IntegrationParamForm
      v-if="showForm && canWrite && param"
      :param="param"
      :busy="busy"
      @busy-change="busy = $event"
      @submitted="onSubmitted"
      @cancel="showForm = false"
    />`;
  const neu=`    <PayModal
      :open="showForm && canWrite && param"
      title="提交配置变更审批"
      width="lg"
      @close="showForm = false"
    >
      <IntegrationParamForm
        :param="param"
        :busy="busy"
        @busy-change="busy = $event"
        @submitted="onSubmitted"
        @cancel="showForm = false"
      />
    </PayModal>`;
  if(!t.includes(old)) console.log('MISS IntegrationParamForm'); else t=t.replace(old,neu);
  return t;
});
// RouteRuleListPanel wrap RouteRuleForm
rw('apps/op/src/views/route/RouteRuleListPanel.vue', t=>{
  t=addUiImport(t,'PayModal');
  const old=`    <RouteRuleForm
      v-if="showForm"
      :key="editing?.rule_no ?? 'new'"
      :initial="editing"
      :saving="saving"
      @submit="submit"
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
        @submit="submit"
        @cancel="showForm = false"
      />
    </PayModal>`;
  if(!t.includes(old)) console.log('MISS RouteRuleForm'); else t=t.replace(old,neu);
  return t;
});
console.log('op batch1 done');
