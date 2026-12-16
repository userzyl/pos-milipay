const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
function ensureUiImport(t, names){
  const re=/import\s*\{([^{}]*)\}\s*from\s*'@pos-web\/ui'/;
  const m=t.match(re);
  if(!m){ return `import { ${names.join(', ')} } from '@pos-web/ui'\n`+t; }
  const entries=[];
  for(const line of m[1].split('\n')) for(const part of line.split(',')){ const e=part.trim(); if(e) entries.push(e); }
  for(const n of names) if(!entries.includes(n)) entries.push(n);
  if(entries.length<=4 && !m[1].includes('\n')){
    return t.replace(re, `import { ${entries.join(', ')} } from '@pos-web/ui'`);
  }
  const out='import {\n  '+entries.join(',\n  ')+'\n} from \'@pos-web/ui\'';
  return t.replace(re,out);
}
function wrapForm(file, openTag, modalOpen, titleAttr, closeExpr){
  rw(file,t=>{
    t=ensureUiImport(t,['PayModal']);
    if(!t.includes(openTag)){ console.log('MISS',file,openTag.slice(0,60)); return t; }
    t=t.replace(openTag, `    <PayModal
      :open="${modalOpen}"
      ${titleAttr}
      width="lg"
      @close="${closeExpr}"
    >
      <form${openTag.replace(/^\s*<form v-if="[^"]*"/,'')}`);
    // Wait: replacement above drops v-if and leaves class/attrs; openTag may have v-if not first? handle fallback
    const i=t.lastIndexOf('</form>');
    if(i<0){ console.log('MISS /form',file); return t; }
    t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
    return t;
  });
}
// AgentsPanel
rw('apps/sp/src/views/AgentsPanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const open='    <form v-if="showCreate" class="create-form" @submit.prevent="create">';
  if(!t.includes(open)){console.log('MISS Agents form');return t;}
  t=t.replace(open, `    <PayModal
      :open="showCreate"
      title="新增代理"
      width="md"
      @close="showCreate = false"
    >
      <form class="create-form" @submit.prevent="create">`);
  const i=t.lastIndexOf('</form>');
  t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
  return t;
});
// PartnerInvoicesView
rw('apps/sp/src/views/PartnerInvoicesView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const open='    <form v-if="showApply" class="apply-form" @submit.prevent="apply">';
  if(!t.includes(open)){console.log('MISS SPI form');return t;}
  t=t.replace(open, `    <PayModal
      :open="showApply"
      title="申请发票"
      width="md"
      @close="showApply = false"
    >
      <form class="apply-form" @submit.prevent="apply">`);
  const i=t.lastIndexOf('</form>');
  t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
  return t;
});
// PartnerStaffView
rw('apps/sp/src/views/PartnerStaffView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const loginName = ref('')", "const loginName = ref('')\nconst showCreate = ref(false)");
  const oldFormStart='      <form v-if="canWrite" class="toolbar" @submit.prevent="create">';
  if(!t.includes(oldFormStart)){console.log('MISS SPStaff form');return t;}
  // replace form with button + modal; find end of form
  const si=t.indexOf(oldFormStart);
  const ei=t.indexOf('</form>', si)+'</form>'.length;
  const inner=t.slice(si+oldFormStart.length, ei-'</form>'.length);
  const block=`      <button v-if="canWrite" type="button" class="primary-button" @click="showCreate = true">新增子账号</button>

      <PayModal
        :open="showCreate && canWrite"
        title="新建子账号"
        width="sm"
        @close="showCreate = false"
      >
        <form class="toolbar" @submit.prevent="create">${inner}          <button type="button" @click="showCreate = false">取消</button>
        </form>
      </PayModal>`;
  t=t.slice(0,si)+block+t.slice(ei);
  t=t.replace("  loginName.value = ''\n  await load()", "  loginName.value = ''\n  showCreate.value = false\n  await load()");
  return t;
});
// PromotersPanel
rw('apps/sp/src/views/PromotersPanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const name = ref('')", "const name = ref('')\nconst showCreate = ref(false)");
  const old=`      <form v-if="props.canCreate" class="create-form" @submit.prevent="create">
        <input v-model="name" placeholder="推广员姓名" />
        <button type="submit" class="primary-button" :disabled="saving">新增推广员</button>
      </form>`;
  const neu=`      <button v-if="props.canCreate" type="button" class="primary-button" @click="showCreate = true">新增推广员</button>`;
  if(!t.includes(old)){console.log('MISS Promoters form');}
  else {
    t=t.replace(old, neu);
    const marker=`    <p v-if="actionError" class="error" role="alert">{{ actionError }}</p>`;
    const modal=`    <PayModal
      :open="showCreate && props.canCreate"
      title="新增推广员"
      width="sm"
      @close="showCreate = false"
    >
      <form class="create-form" @submit.prevent="create">
        <input v-model="name" placeholder="推广员姓名" />
        <div class="form-actions">
          <button type="button" class="button-ghost" @click="showCreate = false">取消</button>
          <button type="submit" class="primary-button" :disabled="saving">提交</button>
        </div>
      </form>
    </PayModal>

    `;
    t=t.replace(marker, modal+marker);
  }
  return t;
});
// PartnerTicketsView: wrap TicketCreateForm
rw('apps/sp/src/views/PartnerTicketsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <TicketCreateForm
      v-if="showCreate"
      :saving="saving"
      @submit="create"
      @cancel="showCreate = false"
    />`;
  const neu=`    <PayModal
      :open="showCreate"
      title="新建工单"
      width="md"
      @close="showCreate = false"
    >
      <TicketCreateForm
        :saving="saving"
        @submit="create"
        @cancel="showCreate = false"
      />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS SP tickets create');} else t=t.replace(old,neu);
  // wrap TicketReplyForm
  const repOld=`    <TicketReplyForm
      v-if="detail && canReply"`;
  if(t.includes(repOld)){
    const si=t.indexOf(repOld);
    const nextTag='/>';
    const ei=t.indexOf('/>', si)+2;
    const block=t.slice(si,ei);
    const inner=block.replace('    <TicketReplyForm\n      v-if="detail && canReply"', '      <TicketReplyForm\n        v-if="detail && canReply"').split('\n').map((l,i)=>i===0?'      <TicketReplyForm':l.trimStart().length?l:l);
    // simpler: keep inner props prefixed; rebuild from attrs
    const attrs=block.split('\n').slice(2).join('\n').replace(/\/>$/,'');
    const wrapped=`    <PayModal
      :open="detail !== null && canReply"
      title="回复工单"
      width="md"
      @close="detail = null"
    >
      <TicketReplyForm
        v-if="detail && canReply"
${attrs.split('\n').map(l=>'  '+l).join('\n')}      />
    </PayModal>`;
    t=t.slice(0,si)+wrapped+t.slice(ei);
  }
  return t;
});
// PartnerMerchantsView wrap MerchantActionForm
rw('apps/sp/src/views/PartnerMerchantsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <MerchantActionForm
      v-if="formMode"
      :mode="formMode"
      :saving="saving"
      @submit="submitForm"
      @cancel="formMode = null"
    />`;
  const neu=`    <PayModal
      :open="formMode !== null"
      :title="formMode === 'change' ? '发起商户变更' : '代客进件'"
      width="xl"
      @close="formMode = null"
    >
      <MerchantActionForm
        v-if="formMode"
        :mode="formMode"
        :saving="saving"
        @submit="submitForm"
        @cancel="formMode = null"
      />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS SP merchants MerchantActionForm');} else t=t.replace(old,neu);
  return t;
});
// MCH: MchInvoicesView
rw('apps/mch/src/views/MchInvoicesView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const open='    <form v-if="showApply" class="apply-form" @submit.prevent="apply">';
  if(!t.includes(open)){console.log('MISS MchInv form');return t;}
  t=t.replace(open, `    <PayModal
      :open="showApply"
      title="申请发票"
      width="md"
      @close="showApply = false"
    >
      <form class="apply-form" @submit.prevent="apply">`);
  const i=t.lastIndexOf('</form>');
  t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
  return t;
});
// MchStaffView
rw('apps/mch/src/views/MchStaffView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <MchStaffCreateForm
      v-if="showCreate"
      :saving="saving"
      @submit="create"
      @cancel="showCreate = false"
    />`;
  const neu=`    <PayModal
      :open="showCreate"
      title="新增员工"
      width="md"
      @close="showCreate = false"
    >
      <MchStaffCreateForm
        :saving="saving"
        @submit="create"
        @cancel="showCreate = false"
      />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS MchStaff form');} else t=t.replace(old,neu);
  return t;
});
// MchStoresView
rw('apps/mch/src/views/MchStoresView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <MchStoreForm
      v-if="showForm"
      :key="editing?.store_no ?? 'new'"
      :initial="editing"
      :saving="saving"
      @submit="save"
      @cancel="showForm = false"
    />`;
  const neu=`    <PayModal
      :open="showForm"
      :title="editing ? '编辑门店' : '新增门店'"
      width="lg"
      @close="showForm = false"
    >
      <MchStoreForm
        :key="editing?.store_no ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="save"
        @cancel="showForm = false"
      />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS MchStore form');} else t=t.replace(old,neu);
  return t;
});
// MchTerminalsView
rw('apps/mch/src/views/MchTerminalsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <MchTerminalForm v-if="showForm" :saving="saving" @submit="save" @cancel="showForm = false" />`;
  const neu=`    <PayModal
      :open="showForm"
      title="新增终端"
      width="md"
      @close="showForm = false"
    >
      <MchTerminalForm v-if="showForm" :saving="saving" @submit="save" @cancel="showForm = false" />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS MchTerminal form');} else t=t.replace(old,neu);
  return t;
});
// MchTicketsView create + reply
rw('apps/mch/src/views/MchTicketsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <TicketCreateForm
      v-if="showCreate"
      :saving="saving"
      @submit="create"
      @cancel="showCreate = false"
    />`;
  const neu=`    <PayModal
      :open="showCreate"
      title="新建工单"
      width="md"
      @close="showCreate = false"
    >
      <TicketCreateForm
        :saving="saving"
        @submit="create"
        @cancel="showCreate = false"
      />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS MchTickets create');} else t=t.replace(old,neu);
  const repOld=`    <TicketReplyForm
      v-if="detail && canReply"`;
  if(t.includes(repOld)){
    const si=t.indexOf(repOld);
    const ei=t.indexOf('/>', si)+2;
    const block=t.slice(si,ei);
    const attrs=block.split('\n').slice(2).join('\n').replace(/\/>$/,'');
    const wrapped=`    <PayModal
      :open="detail !== null && canReply"
      title="回复工单"
      width="md"
      @close="detail = null"
    >
      <TicketReplyForm
        v-if="detail && canReply"
${attrs.split('\n').map(l=>'  '+l).join('\n')}      />
    </PayModal>`;
    t=t.slice(0,si)+wrapped+t.slice(ei);
  }
  return t;
});
// AppListPanel
rw('apps/mch/src/views/apps/AppListPanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <MchAppForm
      v-if="showForm"
      :key="editing?.appId ?? 'new'"
      :initial="editing"
      :saving="saving"
      @submit="save"
      @cancel="showForm = false"
    />`;
  const neu=`    <PayModal
      :open="showForm"
      :title="editing ? '编辑应用' : '创建应用'"
      width="lg"
      @close="showForm = false"
    >
      <MchAppForm
        :key="editing?.appId ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="save"
        @cancel="showForm = false"
      />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS AppList form');} else t=t.replace(old,neu);
  return t;
});
// RefundsView
rw('apps/mch/src/views/trade/RefundsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const open='    <form v-if="showApply" class="apply-form" @submit.prevent="submitApply">';
  if(!t.includes(open)){console.log('MISS MchRefund form');return t;}
  t=t.replace(open, `    <PayModal
      :open="showApply"
      title="发起退款"
      width="md"
      @close="showApply = false"
    >
      <form class="apply-form" @submit.prevent="submitApply">`);
  const i=t.lastIndexOf('</form>');
  t=t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
  return t;
});
// DmAppsView
rw('apps/dm/src/views/DmAppsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <DmAppForm v-if="showCreate" :saving="saving" @submit="create" @cancel="showCreate = false" />`;
  const neu=`    <PayModal
      :open="showCreate"
      title="创建应用"
      width="md"
      @close="showCreate = false"
    >
      <DmAppForm v-if="showCreate" :saving="saving" @submit="create" @cancel="showCreate = false" />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS DmAppForm');} else t=t.replace(old,neu);
  return t;
});
// DmTradesView
rw('apps/dm/src/views/DmTradesView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <DmRefundForm
      v-if="showRefund"
      :saving="saving"
      @submit="submitRefund"
      @cancel="showRefund = false"
    />`;
  const neu=`    <PayModal
      :open="showRefund"
      title="发起退款"
      width="md"
      @close="showRefund = false"
    >
      <DmRefundForm
        :saving="saving"
        @submit="submitRefund"
        @cancel="showRefund = false"
      />
    </PayModal>`;
  if(!t.includes(old)){console.log('MISS DmRefundForm');} else t=t.replace(old,neu);
  return t;
});
console.log('sp/mch/dm batch done');
