<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { RouteRule, RouteRulePayload } from '@/api/route'

/** 路由规则编辑表单；只负责收集字段与基础校验，提交由页面执行。 */
const props = withDefaults(
  defineProps<{
    initial?: RouteRule | null
    saving?: boolean
  }>(),
  {
    initial: null,
    saving: false
  }
)

const emit = defineEmits<{
  submit: [payload: RouteRulePayload]
  cancel: []
}>()

const initial = props.initial
const form = reactive({
  rule_no: initial?.rule_no ?? '',
  rule_name: initial?.rule_name ?? '',
  priority: initial?.priority === undefined ? '100' : String(initial.priority),
  scene_code: initial?.scene_code ?? '',
  category_code: initial?.category_code ?? '',
  amount_min:
    initial?.amount_min === null || initial?.amount_min === undefined
      ? ''
      : String(initial.amount_min),
  amount_max:
    initial?.amount_max === null || initial?.amount_max === undefined
      ? ''
      : String(initial.amount_max),
  region_code: initial?.region_code ?? '',
  target_json: initial?.target_json ?? '',
  version: initial?.version ?? 'v1',
  effective_from: initial?.effective_from ? initial.effective_from.slice(0, 16) : '',
  status: initial?.status ?? 'DRAFT'
})
const localError = ref('')

function optionalAmount(value: string): number | null {
  if (!value.trim()) return null
  const parsed = Number(value)
  return Number.isSafeInteger(parsed) ? parsed : Number.NaN
}

function onSubmit(): void {
  localError.value = ''
  const priority = Number(form.priority)
  if (!form.rule_no.trim() || !form.rule_name.trim() || !Number.isSafeInteger(priority)) {
    localError.value = '规则号、规则名称、优先级必填且优先级为整数'
    return
  }
  const amountMin = optionalAmount(form.amount_min)
  const amountMax = optionalAmount(form.amount_max)
  if (Number.isNaN(amountMin) || Number.isNaN(amountMax)) {
    localError.value = '金额上下限必须是整数分'
    return
  }
  if (!form.target_json.trim()) {
    localError.value = '目标 JSON 必填'
    return
  }
  emit('submit', {
    id: initial?.id,
    rule_no: form.rule_no.trim(),
    rule_name: form.rule_name.trim(),
    priority,
    scene_code: form.scene_code.trim(),
    category_code: form.category_code.trim(),
    amount_min: amountMin,
    amount_max: amountMax,
    region_code: form.region_code.trim() || null,
    target_json: form.target_json.trim(),
    version: form.version.trim() || 'v1',
    effective_from: form.effective_from ? form.effective_from : null,
    status: form.status
  })
}
</script>

<template>
  <form class="rule-form" @submit.prevent="onSubmit">
    <header class="rule-form__header">
      <h3>{{ initial ? '编辑路由规则' : '新建路由规则' }}</h3>
      <button type="button" class="link-button" @click="emit('cancel')">关闭</button>
    </header>
    <p v-if="localError" class="rule-form__error" role="alert">{{ localError }}</p>
    <div class="rule-form__grid">
      <label class="field"><span>规则号</span><input v-model="form.rule_no" /></label>
      <label class="field"><span>规则名称</span><input v-model="form.rule_name" /></label>
      <label class="field"
        ><span>优先级</span><input v-model="form.priority" inputmode="numeric"
      /></label>
      <label class="field"><span>场景</span><input v-model="form.scene_code" /></label>
      <label class="field"><span>类目</span><input v-model="form.category_code" /></label>
      <label class="field"><span>区域</span><input v-model="form.region_code" /></label>
      <label class="field"
        ><span>金额下限（分）</span><input v-model="form.amount_min" inputmode="numeric"
      /></label>
      <label class="field"
        ><span>金额上限（分）</span><input v-model="form.amount_max" inputmode="numeric"
      /></label>
      <label class="field"><span>版本</span><input v-model="form.version" /></label>
      <label class="field"
        ><span>生效时间</span><input v-model="form.effective_from" type="datetime-local"
      /></label>
      <label class="field">
        <span>状态</span>
        <select v-model="form.status">
          <option value="DRAFT">草稿</option>
          <option value="EFFECTIVE">生效中</option>
          <option value="EXPIRED">已失效</option>
        </select>
      </label>
    </div>
    <label class="field"
      ><span>目标 JSON</span><textarea v-model="form.target_json" rows="4" />
    </label>
    <div class="rule-form__actions">
      <button type="submit" class="primary-button" :disabled="saving">
        {{ saving ? '保存中' : '保存' }}
      </button>
    </div>
  </form>
</template>

<style scoped>
.rule-form {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.rule-form__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.rule-form__header h3 {
  margin: 0;
  font-size: 16px;
}

.rule-form__grid {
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

.rule-form__error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--pay-color-danger);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--pay-radius);
}

.rule-form__actions {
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
