<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { RiskRule, RiskRuleDraft } from '@/api/risk'

/** 风控规则发布表单；发布即生成新版本，旧版本由后端置 EXPIRED。 */
const props = withDefaults(
  defineProps<{
    initial?: RiskRule | null
    saving?: boolean
  }>(),
  {
    initial: null,
    saving: false
  }
)

const emit = defineEmits<{
  submit: [draft: RiskRuleDraft]
  cancel: []
}>()

const initial = props.initial
const form = reactive({
  rule_no: initial?.rule_no ?? '',
  rule_type: initial?.rule_type ?? '',
  dimension: initial?.dimension ?? 'AMOUNT',
  condition_json: initial?.condition_json ?? '',
  action: initial?.action ?? 'REVIEW',
  priority: initial?.priority === undefined ? '100' : String(initial.priority),
  effective_from: initial?.effective_from ? initial.effective_from.slice(0, 16) : ''
})
const localError = ref('')

const DIMENSIONS = ['AMOUNT', 'FREQ', 'REGION', 'IP', 'DEVICE', 'TIME']
const ACTIONS = ['PASS', 'REVIEW', 'BLOCK']

function onSubmit(): void {
  localError.value = ''
  const priority = Number(form.priority)
  if (!form.rule_type.trim()) {
    localError.value = '规则对象必填'
    return
  }
  if (!form.condition_json.trim()) {
    localError.value = '条件 JSON 必填'
    return
  }
  if (!Number.isSafeInteger(priority)) {
    localError.value = '优先级必须是整数'
    return
  }
  emit('submit', {
    rule_no: form.rule_no.trim() || undefined,
    rule_type: form.rule_type.trim(),
    dimension: form.dimension,
    condition_json: form.condition_json.trim(),
    action: form.action,
    priority,
    effective_from: form.effective_from || null
  })
}
</script>

<template>
  <form class="risk-form" @submit.prevent="onSubmit">
    <header class="risk-form__header">
      <h3>{{ initial ? '发布新版本' : '新建规则' }}</h3>
      <button type="button" class="link-button" @click="emit('cancel')">关闭</button>
    </header>
    <p class="risk-form__hint">
      发布后生成新版本；规则号留空由后端生成。维度仅 AMOUNT/FREQ/REGION/IP/DEVICE/TIME，动作仅
      PASS/REVIEW/BLOCK。
    </p>
    <p v-if="localError" class="risk-form__error" role="alert">{{ localError }}</p>
    <div class="risk-form__grid">
      <label class="field"
        ><span>规则号</span><input v-model="form.rule_no" placeholder="留空自动生成"
      /></label>
      <label class="field"><span>规则对象</span><input v-model="form.rule_type" /></label>
      <label class="field">
        <span>维度</span>
        <select v-model="form.dimension">
          <option v-for="item in DIMENSIONS" :key="item" :value="item">{{ item }}</option>
        </select>
      </label>
      <label class="field">
        <span>动作</span>
        <select v-model="form.action">
          <option v-for="item in ACTIONS" :key="item" :value="item">{{ item }}</option>
        </select>
      </label>
      <label class="field"
        ><span>优先级</span><input v-model="form.priority" inputmode="numeric"
      /></label>
      <label class="field"
        ><span>生效时间</span><input v-model="form.effective_from" type="datetime-local"
      /></label>
    </div>
    <label class="field"
      ><span>条件 JSON</span><textarea v-model="form.condition_json" rows="4" />
    </label>
    <div class="risk-form__actions">
      <button type="submit" class="primary-button" :disabled="saving">
        {{ saving ? '发布中' : '发布' }}
      </button>
    </div>
  </form>
</template>

<style scoped>
.risk-form {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.risk-form__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.risk-form__header h3 {
  margin: 0;
  font-size: 16px;
}

.risk-form__hint {
  margin: 0 0 12px;
  color: var(--pay-color-text-secondary);
  font-size: 13px;
}

.risk-form__grid {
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

.risk-form__error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--pay-color-danger);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--pay-radius);
}

.risk-form__actions {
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
