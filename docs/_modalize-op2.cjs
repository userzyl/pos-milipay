const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
function ensureUiImport(t, names){
  const re=/import\s*\{([\s\S]*?)\}\s*from\s*'@pos-web\/ui'/;
  const m=t.match(re);
  if(!m){ return `import { ${names.join(', ')} } from '@pos-web/ui'\n`+t; }
  const entries=[];
  for(const line of m[1].split('\n')) for(const part of line.split(',')){ const e=part.trim(); if(e) entries.push(e); }
  for(const n of names) if(!entries.includes(n)) entries.push(n);
  const out='import {\n  '+entries.join(',\n  ')+'\n} from \'@pos-web/ui\'';
  return t.replace(re,out);
}
function wrapFormBlock(t, openTag, modalOpenTag, closeSuffix='</form>'){
  if(!t.includes(openTag)){ console.log('MISS open', openTag.slice(0,60)); return t; }
  t=t.replace(openTag, modalOpenTag);
  const i=t.lastIndexOf('</form>');
  if(i<0){console.log('MISS close');return t;}
  return t.slice(0,i)+'</form>\n    </PayModal>'+t.slice(i+7);
}
// SettleGuaranteePanel
rw('apps/op/src/views/finance/SettleGuaranteePanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const loading = ref(false)", "const loading = ref(false)\nconst showForm = ref(false)");
  const barBtn=`      <button type="button" class="button is-ghost" :disabled="loading" @click="load">
        查询台账
      </button>`;
  if(!t.includes(barBtn)) console.log('MISS guar bar');
  t=t.replace(barBtn, barBtn+`\n      <button v-if="canWrite" type="button" class="button" @click="showForm = true">保证金操作</button>`);
  t=wrapFormBlock(t,'    <form v-if="canWrite" class="form-grid" @submit.prevent="submit">', `    <PayModal
      :open="showForm && canWrite"
      title="保证金操作"
      width="md"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="submit">`);
  t=t.replace("actionHint.value = `已提交 ${flow.value.biz_type} 流水 ${flow.value.flow_no}`", "actionHint.value = `已提交 ${flow.value.biz_type} 流水 ${flow.value.flow_no}`\n      showForm.value = false");
  return t;
});
// SettleReconPanel
rw('apps/op/src/views/finance/SettleReconPanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const saving = ref(false)", "const saving = ref(false)\nconst showForm = ref(false)");
  const barEnd=`      >
        自动终态
      </button>
    </div>`;
  if(!t.includes(barEnd)) console.log('MISS recon bar');
  t=t.replace(barEnd, `      >
        自动终态
      </button>
      <button v-if="canHandle" type="button" class="button" @click="showForm = true">提交处置</button>
    </div>`);
  t=wrapFormBlock(t,'    <form v-if="canHandle" class="form-grid" @submit.prevent="submitHandle">', `    <PayModal
      :open="showForm && canHandle"
      title="提交差异处置"
      width="md"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="submitHandle">`);
  t=t.replace("actionHint.value = `差异 ${handleDraft.diff_no} 已按 ${handleDraft.action} 处置`", "actionHint.value = `差异 ${handleDraft.diff_no} 已按 ${handleDraft.action} 处置`\n      showForm.value = false");
  return t;
});
// SettleSplitPanel
rw('apps/op/src/views/finance/SettleSplitPanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const saving = ref(false)", "const saving = ref(false)\nconst showForm = ref(false)");
  const hintLine='    <p v-if="actionHint" class="page__hint">{{ actionHint }}</p>';
  if(!t.includes(hintLine)) console.log('MISS split hint');
  t=t.replace(hintLine, hintLine+`\n\n    <div class="panel__bar">\n      <button v-if="canCreate" type="button" class="button" @click="showForm = true">新增分账</button>\n    </div>`);
  t=wrapFormBlock(t,'    <form v-if="canCreate" class="form-grid" @submit.prevent="submit">', `    <PayModal
      :open="showForm && canCreate"
      title="提交分账"
      width="md"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="submit">`);
  t=t.replace("actionHint.value = `已提交 ${created.length} 笔分账`", "actionHint.value = `已提交 ${created.length} 笔分账`\n      showForm.value = false");
  return t;
});
// ExportsView
rw('apps/op/src/views/govern/ExportsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const formError = ref('')", "const formError = ref('')\nconst showForm = ref(false)");
  const bar=`        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
        </div>`;
  if(!t.includes(bar)) console.log('MISS exports bar');
  t=t.replace(bar, `        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
          <button v-if="canCreate" type="button" class="button" @click="showForm = true">新建导出</button>
        </div>`);
  const old=`      <ExportSubmitForm v-if="canCreate" :busy="busy" :errors="formError" @submit="submit" />`;
  const neu=`      <PayModal
        :open="showForm && canCreate"
        title="新建导出任务"
        subtitle="按真实后端契约选择导出域与筛选项；提交后生成可下载任务并留痕"
        width="lg"
        @close="showForm = false"
      >
        <ExportSubmitForm :busy="busy" :errors="formError" @submit="submit" />
      </PayModal>`;
  if(!t.includes(old)) console.log('MISS exports form'); else t=t.replace(old,neu);
  t=t.replace("    await load()\n  } catch (caught) {\n    formError.value = describeRequestError(caught)", "    await load()\n    showForm.value = false\n  } catch (caught) {\n    formError.value = describeRequestError(caught)");
  return t;
});
// JobDefinitionsView
rw('apps/op/src/views/govern/JobDefinitionsView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const createOld=`      <JobCreateForm
        v-if="showCreate && canCreate"
        :submitter-id="submitterId"
        @submit="submitCreate"
        @cancel="showCreate = false"
      />`;
  const createNew=`      <PayModal
        :open="showCreate && canCreate"
        title="新建任务定义"
        width="lg"
        @close="showCreate = false"
      >
        <JobCreateForm
          :submitter-id="submitterId"
          @submit="submitCreate"
          @cancel="showCreate = false"
        />
      </PayModal>`;
  if(!t.includes(createOld)) console.log('MISS job create'); else t=t.replace(createOld,createNew);
  const editOldStart=`      <JobEditForm
        v-if="editing"`;
  const editEnd=`        @cancel="editing = null"
      />`;
  if(!t.includes(editOldStart) || !t.includes(editEnd)) console.log('MISS job edit');
  else {
    const start=t.indexOf(editOldStart);
    const end=t.indexOf(editEnd,start)+editEnd.length;
    const block=t.slice(start,end);
    const inner=block.replace(`      <JobEditForm
        v-if="editing"`, `        <JobEditForm`).replace(/\n      \/>$/, '\n        />');
    const wrapped=`      <PayModal
        :open="editing !== null"
        :title="editing ? \`编辑任务定义 · \${editing.job_code}\` : '编辑任务定义'"
        width="lg"
        @close="editing = null"
      >\n`+inner.split('\n').map(l=>'  '+l).join('\n').replace(/^  /,'  ')+`\n      </PayModal>`;
    // careful: inner already indented 8; re-indent +2
    t=t.slice(0,start)+wrapped+t.slice(end);
  }
  return t;
});
// AccountRowOps
rw('apps/op/src/views/govern/accounts/AccountRowOps.vue', t=>{
  if(!/from '@pos-web\/ui'/.test(t)){
    t=t.replace("import { createIdempotencyKey", "import { PayModal } from '@pos-web/ui'\nimport { createIdempotencyKey");
  } else t=ensureUiImport(t,['PayModal']);
  const start=t.indexOf('    <form v-if="mode.kind === \'edit\'" class="row-ops__form" @submit.prevent="submitEdit">');
  const endMark='    <p v-if="!anyAction" class="row-ops__hint">';
  // find form chain end: last </form> before end of template
  const end=t.indexOf('  </div>\n</template>', start);
  if(start<0 || end<0){console.log('MISS account rowops',start,end);return t;}
  const inner=t.slice(start,end);
  const block=`    <PayModal
      :open="mode.kind !== ''"
      :title="mode.kind === 'edit' ? '编辑账号' : mode.kind === 'disable' ? '停用账号' : '账号交接'"
      width="sm"
      @close="mode.kind = ''"
    >
${inner.split('\n').map(l=>'  '+l).join('\n')}
      <template #footer>
        <button type="button" class="mini" @click="mode.kind = ''">取消</button>
      </template>
    </PayModal>\n`;
  return t.slice(0,start)+block+t.slice(end);
});
console.log('op batch2 done');
