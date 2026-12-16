const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
function ensureUiImport(t, names){
  const re=/import\s*\{([^{}]*)\}\s*from\s*'@pos-web\/ui'/;
  const m=t.match(re);
  if(!m){ return `import { ${names.join(', ')} } from '@pos-web/ui'\n`+t; }
  const entries=[];
  for(const line of m[1].split('\n')) for(const part of line.split(',')){ const e=part.trim(); if(e) entries.push(e); }
  for(const n of names) if(!entries.includes(n)) entries.push(n);
  if(entries.length<=5){ return t.replace(re, `import { ${entries.join(', ')} } from '@pos-web/ui'`); }
  return t.replace(re, 'import {\n  '+entries.join(',\n  ')+'\n} from \'@pos-web/ui\'');
}
// MchProfileView
rw('apps/mch/src/views/MchProfileView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const saving = ref(false)", "const saving = ref(false)\nconst editOpen = ref(false)\nconst changeOpen = ref(false)");
  t=t.replace("    </header>\n\n    <PayPageState v-if=\"state !== 'ready'\"", "      <div class=\"header-actions\">\n        <button v-if=\"canUpdate\" type=\"button\" class=\"primary-button\" @click=\"editOpen = true\">编辑基础资料</button>\n        <button v-if=\"canChange\" type=\"button\" class=\"secondary-button\" @click=\"changeOpen = true\">提交变更单</button>\n      </div>\n    </header>\n\n    <PayPageState v-if=\"state !== 'ready'\"");
  const form1Start='      <form class="profile-form" @submit.prevent="save">';
  const form1End='      </form>';
  const si1=t.indexOf(form1Start);
  const ei1=t.indexOf(form1End, si1)+form1End.length;
  if(si1<0) console.log('MISS MchProfile form1');
  else {
    const inner=t.slice(si1,ei1).replace('<h2 class="form-title">基础资料</h2>','');
    const wrapped=`      <PayModal\n        :open="editOpen"\n        title="编辑基础资料"\n        width="md"\n        @close="editOpen = false"\n      >\n${inner}\n      </PayModal>`;
    t=t.slice(0,si1)+wrapped+t.slice(ei1);
  }
  const form2Start='      <form v-if="canChange" class="profile-form" @submit.prevent="submitChange">';
  const si2=t.indexOf(form2Start);
  const ei2=t.indexOf('      </form>', si2)+'      </form>'.length;
  if(si2<0) console.log('MISS MchProfile form2');
  else {
    let inner=t.slice(si2,ei2).replace('      <form v-if="canChange" class="profile-form" @submit.prevent="submitChange">','      <form v-if="canChange" class="profile-form" @submit.prevent="submitChange">').replace('<h2 class="form-title">提交变更单</h2>','');
    const wrapped=`      <PayModal\n        :open="changeOpen"\n        title="提交变更单"\n        width="md"\n        @close="changeOpen = false"\n      >\n${inner}\n      </PayModal>`;
    t=t.slice(0,si2)+wrapped+t.slice(ei2);
  }
  t=t.replace("    changeForm.material_doc_ref = ''\n    changeForm.rate_version_no = ''", "    changeForm.material_doc_ref = ''\n    changeForm.rate_version_no = ''\n    changeOpen.value = false");
  t=t.replace("      )\n    )\n  } catch (caught) {\n    actionError.value = errorOf(caught)\n  } finally {\n    saving.value = false\n  }\n}\n\nasync function submitChange", "      )\n    )\n    editOpen.value = false\n  } catch (caught) {\n    actionError.value = errorOf(caught)\n  } finally {\n    saving.value = false\n  }\n}\n\nasync function submitChange");
  // add header-actions style if missing
  t=t.replace('<style scoped>', '<style scoped>\n.header-actions { display: flex; gap: 8px; }');
  return t;
});
// DmProfileView
rw('apps/dm/src/views/DmProfileView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const saving = ref(false)", "const saving = ref(false)\nconst editOpen = ref(false)");
  t=t.replace('    </header>\n\n    <PayPageState', '      <button v-if="canUpdate || canSubmit" type="button" class="primary-button" @click="editOpen = true">编辑资料</button>\n    </header>\n\n    <PayPageState');
  const fsStart='      <form class="profile-form" @submit.prevent="save">';
  const si=t.indexOf(fsStart);
  const ei=t.indexOf('      </form>', si)+'      </form>'.length;
  if(si<0) console.log('MISS DmProfile form');
  else {
    const inner=t.slice(si,ei);
    const wrapped=`      <PayModal\n        :open="editOpen"\n        title="编辑商户资料"\n        width="md"\n        @close="editOpen = false"\n      >\n${inner}\n      </PayModal>`;
    t=t.slice(0,si)+wrapped+t.slice(ei);
  }
  t=t.replace("      )\n    )\n  } catch (caught) {\n    actionError.value = errorOf(caught)\n  } finally {\n    saving.value = false\n  }\n}\n\nasync function submit", "      )\n    )\n    editOpen.value = false\n  } catch (caught) {\n    actionError.value = errorOf(caught)\n  } finally {\n    saving.value = false\n  }\n}\n\nasync function submit");
  return t;
});
// PartnerProfilePanel
rw('apps/sp/src/views/biz/PartnerProfilePanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const saving = ref(false)", "const saving = ref(false)\nconst editOpen = ref(false)");
  t=t.replace('    <p v-if="submitResult" class="page__info">', '    <div v-if="canUpdate || canSubmit" class="profile-actions">\n      <button type="button" class="button" @click="editOpen = true">编辑资料</button>\n    </div>\n    <p v-if="submitResult" class="page__info">');
  const fsStart='    <form class="profile-form" @submit.prevent="save">';
  const si=t.indexOf(fsStart);
  const ei=t.indexOf('    </form>', si)+'    </form>'.length;
  if(si<0) console.log('MISS PartnerProfile form');
  else {
    const inner=t.slice(si,ei);
    const wrapped=`    <PayModal\n      :open="editOpen"\n      title="编辑服务商资料"\n      width="md"\n      @close="editOpen = false"\n    >\n${inner}\n    </PayModal>`;
    t=t.slice(0,si)+wrapped+t.slice(ei);
  }
  t=t.replace("    emit('saved', value)", "    emit('saved', value)\n    editOpen.value = false");
  return t;
});
// AppConfigPanel
rw('apps/mch/src/views/apps/AppConfigPanel.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const saving = ref(false)", "const saving = ref(false)\nconst showForm = ref(false)");
  t=t.replace('    <p class="pane__title">回调与白名单</p>', '    <div class="pane__head">\n      <p class="pane__title">回调与白名单</p>\n      <button v-if="canWrite" type="button" class="button" @click="showForm = true">编辑对接配置</button>\n    </div>');
  const fsStart='    <form class="form-grid" @submit.prevent="submit">';
  const si=t.indexOf(fsStart);
  const ei=t.indexOf('    </form>', si)+'    </form>'.length;
  if(si<0) console.log('MISS AppConfig form');
  else {
    const inner=t.slice(si,ei);
    const wrapped=`    <PayModal\n      :open="showForm && canWrite"\n      title="编辑应用对接配置"\n      width="md"\n      @close="showForm = false"\n    >\n${inner}\n    </PayModal>`;
    t=t.slice(0,si)+wrapped+t.slice(ei);
  }
  t=t.replace("    result.value = `已保存应用 ${form.appId} 的回调与白名单。列表接口不回显这两项，实际生效值以平台记录为准。`", "    result.value = `已保存应用 ${form.appId} 的回调与白名单。列表接口不回显这两项，实际生效值以平台记录为准。`\n    showForm.value = false");
  t=t.replace('<style scoped>', '<style scoped>\n.pane__head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }');
  return t;
});
// PartnerRateView
rw('apps/sp/src/views/PartnerRateView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  t=t.replace("const submitOk = ref('')", "const submitOk = ref('')\nconst showForm = ref(false)");
  t=t.replace('    </header>\n\n    <PayPageState', '      <button v-if="canWrite" type="button" class="primary-button" @click="showForm = true">发起调价</button>\n    </header>\n\n    <PayPageState');
  const old=`      <div v-if="canWrite" class="adjust">
        <h2 class="adjust__title">发起自助调价</h2>
        <p v-if="submitOk" class="success" role="status">{{ submitOk }}</p>
        <p v-if="submitError" class="alert" role="alert">{{ submitError }}</p>
        <PartnerRateForm :busy="busy" @submit="onSubmit" />
      </div>`;
  const neu=`      <p v-if="submitOk" class="success" role="status">{{ submitOk }}</p>
      <p v-if="submitError" class="alert" role="alert">{{ submitError }}</p>
      <PayModal
        :open="showForm && canWrite"
        title="发起自助调价"
        width="md"
        @close="showForm = false"
      >
        <PartnerRateForm :busy="busy" @submit="onSubmit" />
      </PayModal>`;
  if(!t.includes(old)) console.log('MISS PartnerRate block'); else t=t.replace(old,neu);
  t=t.replace("    submitOk.value = `已提交：商户 ${result.mch_no}，版本 ${result.version_no}，状态 ${result.status}，自 ${formatDateTime(result.effective_from)} 生效。生效前新订单仍按旧费率。`", "    submitOk.value = `已提交：商户 ${result.mch_no}，版本 ${result.version_no}，状态 ${result.status}，自 ${formatDateTime(result.effective_from)} 生效。生效前新订单仍按旧费率。`\n    showForm.value = false");
  return t;
});
// PartnerDeactivateView: wrap DeactivateForm in PayModal
rw('apps/sp/src/views/PartnerDeactivateView.vue', t=>{
  t=ensureUiImport(t,['PayModal']);
  const old=`      <section v-if="selected" class="block">
        <h2 class="block__title">③ 填写申请</h2>
        <DeactivateForm
          :mch-name="selected.mch_name"
          :submitting="submitting"
          :submit-error="submitError"
          :submitted="submitted"
          @submit="onSubmit"
        />
      </section>`;
  const neu=`      <PayModal
        :open="selected !== null"
        :title="selected ? \`填写停用申请 · \${selected.mch_name}\` : '填写停用申请'"
        width="md"
        @close="selectedNo = ''"
      >
        <DeactivateForm
          v-if="selected"
          :mch-name="selected.mch_name"
          :submitting="submitting"
          :submit-error="submitError"
          :submitted="submitted"
          @submit="onSubmit"
          @close="selectedNo = ''"
        />
      </PayModal>`;
  if(!t.includes(old)) console.log('MISS PartnerDeactivate form'); else t=t.replace(old,neu);
  return t;
});
console.log('profile/config batch done');
