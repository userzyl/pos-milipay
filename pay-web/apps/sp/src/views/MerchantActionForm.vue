<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { PartnerApplyPayload, PartnerChangePayload } from '@/api/partner'

/** P-SP-02 代进件/变更表单；只收集字段，提交由页面执行。 */
const props = withDefaults(
  defineProps<{
    mode: 'apply' | 'change'
    saving?: boolean
  }>(),
  { saving: false }
)

const emit = defineEmits<{
  submit: [payload: PartnerApplyPayload | PartnerChangePayload]
  cancel: []
}>()

const applyForm = reactive({
  mch_no: '',
  mch_name: '',
  channel_code: '',
  scene_code: '',
  source_no: '',
  category_code: '',
  contract_type: 'INDIRECT'
})
const changeForm = reactive({
  mch_no: '',
  change_type: 'SUBJECT',
  material_doc_ref: '',
  rate_version_no: ''
})
const localError = ref('')

const CHANGE_TYPES = ['SUBJECT', 'SETTLE_ACCOUNT', 'RATE', 'STORE']

function onSubmit(): void {
  localError.value = ''
  if (props.mode === 'apply') {
    if (
      !applyForm.mch_name.trim() ||
      !applyForm.channel_code.trim() ||
      !applyForm.scene_code.trim() ||
      !applyForm.source_no.trim() ||
      !applyForm.category_code.trim()
    ) {
      localError.value = '商户名称、渠道、场景、号源、类目必填'
      return
    }
    emit('submit', {
      mch_no: applyForm.mch_no.trim() || undefined,
      mch_name: applyForm.mch_name.trim(),
      channel_code: applyForm.channel_code.trim(),
      scene_code: applyForm.scene_code.trim(),
      source_no: applyForm.source_no.trim(),
      category_code: applyForm.category_code.trim(),
      contract_type: applyForm.contract_type
    })
    return
  }
  if (!changeForm.mch_no.trim() || !changeForm.material_doc_ref.trim()) {
    localError.value = '商户号与材料引用必填'
    return
  }
  emit('submit', {
    mch_no: changeForm.mch_no.trim(),
    change_type: changeForm.change_type,
    material_doc_ref: changeForm.material_doc_ref.trim(),
    rate_version_no: changeForm.rate_version_no.trim()
  })
}
</script>

<template>
  <form class="merchant-form" @submit.prevent="onSubmit">
    <header class="merchant-form__header">
      <h3>{{ mode === 'apply' ? '代客进件' : '发起商户变更' }}</h3>
      <button type="button" class="link-button" @click="emit('cancel')">关闭</button>
    </header>
    <p v-if="localError" class="merchant-form__error" role="alert">{{ localError }}</p>

    <div v-if="mode === 'apply'" class="grid">
      <label class="field"><span>商户名称</span><input v-model="applyForm.mch_name" /></label>
      <label class="field"><span>商户号（可选）</span><input v-model="applyForm.mch_no" /></label>
      <label class="field"><span>渠道</span><input v-model="applyForm.channel_code" /></label>
      <label class="field"><span>场景</span><input v-model="applyForm.scene_code" /></label>
      <label class="field"><span>号源号</span><input v-model="applyForm.source_no" /></label>
      <label class="field"><span>类目</span><input v-model="applyForm.category_code" /></label>
      <label class="field">
        <span>合同类型</span>
        <select v-model="applyForm.contract_type">
          <option value="INDIRECT">间连</option>
        </select>
      </label>
    </div>

    <div v-else class="grid">
      <label class="field"><span>商户号</span><input v-model="changeForm.mch_no" /></label>
      <label class="field">
        <span>变更类型</span>
        <select v-model="changeForm.change_type">
          <option v-for="item in CHANGE_TYPES" :key="item" :value="item">{{ item }}</option>
        </select>
      </label>
      <label class="field"
        ><span>材料引用</span><input v-model="changeForm.material_doc_ref"
      /></label>
      <label class="field"
        ><span>费率版本号</span><input v-model="changeForm.rate_version_no"
      /></label>
    </div>

    <div class="merchant-form__actions">
      <button type="submit" class="primary-button" :disabled="saving">
        {{ saving ? '提交中' : '提交' }}
      </button>
    </div>
  </form>
</template>

<style scoped>
.merchant-form {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.merchant-form__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.merchant-form__header h3 {
  margin: 0;
  font-size: 16px;
}

.grid {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  margin-bottom: 12px;
}

.field input,
.field select {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.merchant-form__error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--pay-color-danger);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--pay-radius);
}

.merchant-form__actions {
  display: flex;
  justify-content: flex-end;
}

.primary-button {
  padding: 6px 16px;
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
