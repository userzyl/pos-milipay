const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
function ensureUiImport(t, names){
  const re=/import\s*\{([^{}]*)\}\s*from\s*'@pos-web\/ui'/;
  const m=t.match(re);
  if(!m){ return `import { ${names.join(', ')} } from '@pos-web/ui'\n`+t; }
  const entries=[];
  for(const line of m[1].split('\n')) for(const part of line.split(',')){ const e=part.trim(); if(e) entries.push(e); }
  for(const n of names) if(!entries.includes(n)) entries.push(n);
  if(entries.length<=5) return t.replace(re, `import { ${entries.join(', ')} } from '@pos-web/ui'`);
  return t.replace(re, 'import {\n  '+entries.join(',\n  ')+'\n} from \'@pos-web/ui\'');
}
// MchTicketsView
rw('apps/mch/src/views/MchTicketsView.vue', t=>{
  t=t.replace("const showCreate = ref(false)", "const showCreate = ref(false)\nconst replyOpen = ref(false)");
  t=t.replace("async function reply(content: string): Promise<void> {", "function openReply(row: Record<string, unknown>): void {\n  detail.value = row as unknown as MchTicket\n  replyOpen.value = true\n  actionError.value = ''\n}\n\nasync function reply(content: string): Promise<void> {");
  t=t.replace("    await replyMchTicket({ ticket_no: ticketNo, content: content.trim() }, createIdempotencyKey())\n    await load()", "    await replyMchTicket({ ticket_no: ticketNo, content: content.trim() }, createIdempotencyKey())\n    replyOpen.value = false\n    await load()");
  t=t.replace(`      :open="detail !== null && canReply"
      title="回复工单"
      width="md"
      @close="detail = null"`, `      :open="replyOpen && detail !== null && canReply"
      title="回复工单"
      width="md"
      @close="replyOpen = false"`);
  t=t.replace(`        @submit="reply"
            />`, `        @submit="reply"
        @cancel="replyOpen = false"
      />`);
  t=t.replace(`        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>`, `        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canReply" type="button" class="link-button" @click="openReply(record)">
          回复
        </button>`);
  return t;
});
// PartnerTicketsView
rw('apps/sp/src/views/PartnerTicketsView.vue', t=>{
  t=t.replace("const showCreate = ref(false)", "const showCreate = ref(false)\nconst replyOpen = ref(false)");
  t=t.replace("async function reply(content: string): Promise<void> {", "function openReply(row: Record<string, unknown>): void {\n  detail.value = row as unknown as PartnerTicket\n  replyOpen.value = true\n  actionError.value = ''\n}\n\nasync function reply(content: string): Promise<void> {");
  t=t.replace("    await replyPartnerTicket({ ticket_no: ticketNo, content: content.trim() }, createIdempotencyKey())\n    await load()", "    await replyPartnerTicket({ ticket_no: ticketNo, content: content.trim() }, createIdempotencyKey())\n    replyOpen.value = false\n    await load()");
  t=t.replace(`      :open="detail !== null && canReply"
      title="回复工单"
      width="md"
      @close="detail = null"`, `      :open="replyOpen && detail !== null && canReply"
      title="回复工单"
      width="md"
      @close="replyOpen = false"`);
  t=t.replace(`        @submit="reply"
            />`, `        @submit="reply"
        @cancel="replyOpen = false"
      />`);
  t=t.replace(`        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>`, `        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canReply" type="button" class="link-button" @click="openReply(record)">
          回复
        </button>`);
  return t;
});
// AccountsPanel wrap AccountCreateForm
rw('apps/op/src/views/govern/AccountsPanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`    <section v-if="creating && canCreate" class="create-block">
      <h3 class="create-block__title">新建账号</h3>
      <AccountCreateForm
        :operator-scope="operatorScope"
        :roles="roles"
        :busy="actions.busy.value"
        :readonly="readonly"
        @submit="onCreate"
        @cancel="creating = false"
      />
    </section>`;
  const neu=`    <PayModal
      :open="creating && canCreate"
      title="新建账号"
      width="lg"
      @close="creating = false"
    >
      <AccountCreateForm
        :operator-scope="operatorScope"
        :roles="roles"
        :busy="actions.busy.value"
        :readonly="readonly"
        @submit="onCreate"
        @cancel="creating = false"
      />
    </PayModal>`;
  if(!t.includes(old)) console.log('MISS Accounts create'); else t=t.replace(old,neu);
  return t;
});
// BatchRateForm convert to modal
rw('apps/op/src/views/sp/rate/BatchRateForm.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const busy = ref(false)", "const busy = ref(false)\nconst showForm = ref(false)");
  const tplStart=t.indexOf('<template>');
  const tplEnd=t.indexOf('</template>', tplStart)+'</template>'.length;
  const oldTpl=t.slice(tplStart,tplEnd);
  const innerFieldsStart=oldTpl.indexOf('    <div class="batch__fields">');
  const fieldsEnd=oldTpl.indexOf('    <button type="button" class="button" :disabled="busy" @click="submit">');
  // capture fields block through button end
  const submitBtnEnd=oldTpl.indexOf('</button>', fieldsEnd)+'</button>'.length;
  const fieldsBlock=oldTpl.slice(innerFieldsStart, fieldsEnd);
  const buttonBlock=oldTpl.slice(fieldsEnd, submitBtnEnd);
  const newTpl=`<template>
  <section v-if="canBatch" class="batch">
    <header class="batch__head">
      <h3 class="batch__title">批量调价</h3>
      <span class="batch__note">整单拒绝，不做部分成功</span>
      <button type="button" class="button" @click="showForm = true">发起批量调价</button>
    </header>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionNotice" class="page__info" role="status">{{ actionNotice }}</p>

    <PayModal
      :open="showForm"
      title="批量调价"
      subtitle="整单拒绝，不做部分成功"
      width="md"
      @close="showForm = false"
    >
${fieldsBlock.replace(/^/gm,'  ')}${buttonBlock.replace(/^/gm,'  ')}
    </PayModal>
  </section>
</template>`;
  t=t.slice(0,tplStart)+newTpl+t.slice(tplEnd);
  t=t.replace("    emit('refresh')\n  } catch (caught) {\n    actionError.value = errorOf(caught)", "    emit('refresh')\n    showForm.value = false\n  } catch (caught) {\n    actionError.value = errorOf(caught)");
  return t;
});
console.log('tickets/accounts/batch done');
