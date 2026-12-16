<script setup lang="ts">
import { reactive, ref } from 'vue'
import { statusLabel } from '@pos-web/shared'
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

/**
 * 表单字段必须对齐 `/v1/admin/risk/rule` 的**真实入参**（rule_no / rule_name / threshold，
 * 以及可选的 risk_level / scene / action）。
 *
 * 原实现是一套不存在的字段（rule_type / dimension / condition_json / priority /
 * effective_from）——提交上去后端一条都读不到。这里按实际契约重写。
 */
const initial = props.initial
const form = reactive({
  rule_no: initial?.rule_no ?? '',
  rule_name: initial?.rule_name ?? '',
  threshold: initial?.threshold ?? '',
  risk_level: initial?.risk_level ?? 'MEDIUM',
  scene: initial?.scene ?? '支付',
  action: initial?.action ?? '人工复核'
})
const localError = ref('')

/** 风险等级走字典，下拉选项从字典来（不硬编码英文码）。 */
const RISK_LEVELS = ['LOW', 'MEDIUM', 'HIGH'] as const
const ACTIONS = ['通过', '人工复核', '拦截'] as const

function onSubmit(): void {
  localError.value = ''
  if (!form.rule_name.trim()) {
    localError.value = '规则名称必填'
    return
  }
  if (!form.threshold.trim()) {
    localError.value = '阈值表达式必填'
    return
  }
  emit('submit', {
    rule_no: form.rule_no.trim() || undefined,
    rule_name: form.rule_name.trim(),
    threshold: form.threshold.trim(),
    risk_level: form.risk_level,
    scene: form.scene.trim(),
    action: form.action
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
      发布后生成新版本；规则号留空由后端生成。阈值表达式写成可读的规则，例如「单笔 ≥ ¥50,000」。
    </p>
    <p v-if="localError" class="risk-form__error" role="alert">{{ localError }}</p>
    <div class="risk-form__grid">
      <label class="field"
        ><span>规则号</span><input v-model="form.rule_no" placeholder="留空自动生成"
      /></label>
      <label class="field"><span>规则名称</span><input v-model="form.rule_name" placeholder="如：单笔大额拦截" /></label>
      <label class="field">
        <span>风险等级</span>
        <select v-model="form.risk_level">
          <option v-for="item in RISK_LEVELS" :key="item" :value="item">
            {{ statusLabel('riskLevel', item) }}
          </option>
        </select>
      </label>
      <label class="field">
        <span>适用场景</span>
        <input v-model="form.scene" placeholder="如：支付" />
      </label>
      <label class="field">
        <span>处置动作</span>
        <select v-model="form.action">
          <option v-for="item in ACTIONS" :key="item" :value="item">{{ item }}</option>
        </select>
      </label>
    </div>
    <label class="field"><span>触发阈值</span><input v-model="form.threshold" placeholder="如：单笔 ≥ ¥50,000" /></label>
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
