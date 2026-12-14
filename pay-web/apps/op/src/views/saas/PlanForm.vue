<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { SaasPlan, SaasPlanRequest } from '@/api/saas'

/** 套餐配置表单；价格单位分，六维额度与功能开关来自后端字段。 */
const props = withDefaults(
  defineProps<{
    initial?: SaasPlan | null
    saving?: boolean
  }>(),
  {
    initial: null,
    saving: false
  }
)

const emit = defineEmits<{
  submit: [payload: SaasPlanRequest]
  cancel: []
}>()

const initial = props.initial
const form = reactive({
  plan_no: initial?.plan_no ?? '',
  plan_name: initial?.plan_name ?? '',
  tier: initial?.tier ?? '',
  quota_txn: initial?.quota_txn === undefined ? '' : String(initial.quota_txn),
  quota_mch: initial?.quota_mch === undefined ? '' : String(initial.quota_mch),
  quota_source:
    initial?.quota_source === null || initial?.quota_source === undefined
      ? ''
      : String(initial.quota_source),
  feature_json: initial?.feature_json ?? '',
  sla_level: initial?.sla_level ?? '',
  support_level: initial?.support_level ?? '',
  price: initial?.price === undefined ? '' : String(initial.price),
  status: initial?.status ?? 'ACTIVE'
})
const localError = ref('')

function intValue(value: string): number {
  return Number(value)
}

function onSubmit(): void {
  localError.value = ''
  const quotaTxn = intValue(form.quota_txn)
  const quotaMch = intValue(form.quota_mch)
  const quotaSource = form.quota_source.trim() ? intValue(form.quota_source) : null
  const price = intValue(form.price)
  if (!form.plan_no.trim() || !form.plan_name.trim() || !form.tier.trim()) {
    localError.value = '套餐号、名称、档位必填'
    return
  }
  if (
    !Number.isSafeInteger(quotaTxn) ||
    !Number.isSafeInteger(quotaMch) ||
    (quotaSource !== null && !Number.isSafeInteger(quotaSource)) ||
    !Number.isSafeInteger(price)
  ) {
    localError.value = '额度与价格必须是整数（价格单位为分）'
    return
  }
  emit('submit', {
    id: initial?.id,
    plan_no: form.plan_no.trim(),
    plan_name: form.plan_name.trim(),
    tier: form.tier.trim(),
    quota_txn: quotaTxn,
    quota_mch: quotaMch,
    quota_source: quotaSource,
    feature_json: form.feature_json.trim() || null,
    sla_level: form.sla_level.trim(),
    support_level: form.support_level.trim(),
    price,
    status: form.status
  })
}
</script>

<template>
  <form class="plan-form" @submit.prevent="onSubmit">
    <header class="plan-form__header">
      <h3>{{ initial ? '编辑套餐' : '新建套餐' }}</h3>
      <button type="button" class="link-button" @click="emit('cancel')">关闭</button>
    </header>
    <p v-if="localError" class="plan-form__error" role="alert">{{ localError }}</p>
    <div class="plan-form__grid">
      <label class="field"><span>套餐号</span><input v-model="form.plan_no" /></label>
      <label class="field"><span>名称</span><input v-model="form.plan_name" /></label>
      <label class="field"><span>档位</span><input v-model="form.tier" /></label>
      <label class="field"
        ><span>月笔数额度</span><input v-model="form.quota_txn" inputmode="numeric"
      /></label>
      <label class="field"
        ><span>商户数上限</span><input v-model="form.quota_mch" inputmode="numeric"
      /></label>
      <label class="field"
        ><span>号源数上限</span><input v-model="form.quota_source" inputmode="numeric"
      /></label>
      <label class="field"><span>SLA 档</span><input v-model="form.sla_level" /></label>
      <label class="field"><span>支持档</span><input v-model="form.support_level" /></label>
      <label class="field"
        ><span>价格（分/月）</span><input v-model="form.price" inputmode="numeric"
      /></label>
      <label class="field">
        <span>状态</span>
        <select v-model="form.status">
          <option value="ACTIVE">启用</option>
          <option value="RETIRED">已退役</option>
        </select>
      </label>
    </div>
    <label class="field"
      ><span>功能开关 JSON</span><textarea v-model="form.feature_json" rows="4" />
    </label>
    <div class="plan-form__actions">
      <button type="submit" class="primary-button" :disabled="saving">
        {{ saving ? '保存中' : '保存' }}
      </button>
    </div>
  </form>
</template>

<style scoped>
.plan-form {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.plan-form__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.plan-form__header h3 {
  margin: 0;
  font-size: 16px;
}

.plan-form__grid {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  margin-bottom: 12px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 12px;
  font-size: 13px;
}

.field input,
.field select,
.field textarea {
  padding: 6px 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.plan-form__error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--pay-color-danger);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--pay-radius);
}

.plan-form__actions {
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
