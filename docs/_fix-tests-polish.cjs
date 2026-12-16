const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
// SP PartnerProfileView.test
rw('apps/sp/src/views/PartnerProfileView.test.ts', t=>{
  t=t.replace(`    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    await wrapper.find('input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()`, `    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑资料')?.trigger('click')
    await flushPromises()
    await wrapper.find('form input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()`);
  t=t.replace(`    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    const submit = wrapper.findAll('button').find((button) => button.text() === '提交审核')`, `    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑资料')?.trigger('click')
    await flushPromises()
    const submit = wrapper.findAll('button').find((button) => button.text() === '提交审核')`);
  return t;
});
// DM DmProfileView.test
rw('apps/dm/src/views/DmProfileView.test.ts', t=>{
  t=t.replace(`    const wrapper = mount(DmProfileView)
    await flushPromises()
    await wrapper.find('input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updateDmProfile)).toHaveBeenCalledTimes(1)

    const submit = wrapper.findAll('button').find((button) => button.text() === '提交变更')`, `    const wrapper = mount(DmProfileView)
    await flushPromises()
    const edit = wrapper.findAll('button').find((button) => button.text() === '编辑资料')
    await edit?.trigger('click')
    await flushPromises()
    await wrapper.find('form input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updateDmProfile)).toHaveBeenCalledTimes(1)

    await edit?.trigger('click')
    await flushPromises()
    const submit = wrapper.findAll('button').find((button) => button.text() === '提交变更')`);
  return t;
});
// MCH MchProfileView.test update mocks + modal steps
rw('apps/mch/src/views/MchProfileView.test.ts', t=>{
  t=t.replace(`vi.mock('@/api/mch', () => ({
  fetchMchProfile: vi.fn(),
  updateMchProfile: vi.fn(),
  saveMchChange: vi.fn()
}))`, `vi.mock('@/api/mch', () => ({
  fetchMchProfile: vi.fn(),
  fetchMchGeneralProfile: vi.fn(),
  updateMchProfile: vi.fn(),
  saveMchChange: vi.fn()
}))`);
  t=t.replace("import { fetchMchProfile, saveMchChange, updateMchProfile } from '@/api/mch'", "import { fetchMchGeneralProfile, fetchMchProfile, saveMchChange, updateMchProfile } from '@/api/mch'");
  t=t.replace("    vi.mocked(fetchMchProfile).mockReset()\n    vi.mocked(updateMchProfile).mockReset()", "    vi.mocked(fetchMchProfile).mockReset()\n    vi.mocked(fetchMchGeneralProfile).mockReset()\n    vi.mocked(fetchMchGeneralProfile).mockResolvedValue({\n      contact_name: '',\n      contact_phone: '',\n      address: '',\n      business_hours: '',\n      remark: ''\n    })\n    vi.mocked(updateMchProfile).mockReset()");
  t=t.replace(`    const wrapper = mount(MchProfileView)
    await flushPromises()
    await wrapper.find('input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updateMchProfile)).toHaveBeenCalledTimes(1)

    const forms = wrapper.findAll('form')
    const changeForm = forms.at(1)
    await changeForm?.find('input').setValue('DOC_1')
    await changeForm?.trigger('submit')
    await flushPromises()`, `    const wrapper = mount(MchProfileView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑基础资料')?.trigger('click')
    await flushPromises()
    await wrapper.find('form input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updateMchProfile)).toHaveBeenCalledTimes(1)

    await wrapper.findAll('button').find((button) => button.text() === '提交变更单')?.trigger('click')
    await flushPromises()
    const changeForm = wrapper.findAll('form').at(-1)
    await changeForm?.find('input').setValue('DOC_1')
    await changeForm?.trigger('submit')
    await flushPromises()`);
  return t;
});
// MerchantActionForm remove internal header
rw('apps/sp/src/views/MerchantActionForm.vue', t=>{
  const header=`    <header class="merchant-form__header">
      <h3>{{ mode === 'apply' ? '代客进件' : '发起商户变更' }}</h3>
      <button type="button" class="link-button" @click="emit('cancel')">关闭</button>
    </header>
`;
  if(t.includes(header)) t=t.replace(header,'');
  return t;
});
// JobCreateForm/JobEditForm remove h2 titles inside modal
rw('apps/op/src/views/govern/job-definitions/JobCreateForm.vue', t=>t.replace('    <h2 class="card__title">新建任务定义</h2>\n',''));
rw('apps/op/src/views/govern/job-definitions/JobEditForm.vue', t=>t.replace('    <h2 class="card__title">修改 {{ props.jobCode }} 的调度配置</h2>\n',''));
console.log('tests/polish done');
