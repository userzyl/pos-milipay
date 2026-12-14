<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { DEACTIVATE_REASON_CODES } from '@/api/partner-ext'

/**
 * 停用申请表单（P-SP-11 的第二层子组件，需求 §6.13.2）。
 *
 * 收齐 OpenRequest 中由 UI 提供的字段：reason_code、reason；tenant_id / subject_no
 * 由页面从选中商户取得，subject_type / deactivate_type 由 api 层固定，approval_no 传 null。
 *
 * 三条必须守住的规则：
 * 1. **须勾选人工核对确认**——影响面系统给不了真实值，操作者必须确认已自行核对；
 * 2. 停用原因码必选、原因至少 5 个字，写清「为什么停」；
 * 3. 提交只生成申请单，**审批通过才改状态**——服务商无权直接停商户。
 */
const props = defineProps<{
  mchName: string
  submitting: boolean
  submitError: string
  submitted: { op_no: string; note: string } | null
}>()

const emit = defineEmits<{
  submit: [payload: { reasonCode: string; reason: string; inTransitConfirmed: boolean }]
}>()

const form = reactive({ reasonCode: '', reason: '', inTransitConfirmed: false })
const touched = ref(false)

const reasonTooShort = computed(() => touched.value && form.reason.trim().length < 5)

const blockHint = computed(() => {
  if (!form.reasonCode) return '请选择停用原因码'
  if (form.reason.trim().length < 5) return '停用原因至少 5 个字，需写清为什么停'
  if (!form.inTransitConfirmed) return '请先核对影响面并勾选确认'
  return ''
})

const canSubmit = computed(
  () =>
    !props.submitting &&
    Boolean(form.reasonCode) &&
    form.reason.trim().length >= 5 &&
    form.inTransitConfirmed
)

function submit(): void {
  touched.value = true
  if (!canSubmit.value) return
  emit('submit', {
    reasonCode: form.reasonCode,
    reason: form.reason.trim(),
    inTransitConfirmed: form.inTransitConfirmed
  })
  form.reasonCode = ''
  form.reason = ''
  form.inTransitConfirmed = false
  touched.value = false
}
</script>

<template>
  <label class="field">
    <span>停用对象</span>
    <input class="static" :value="props.mchName" readonly aria-readonly="true" />
  </label>

  <label class="field">
    <span>停用原因码（必选）</span>
    <select v-model="form.reasonCode" @blur="touched = true">
      <option value="">请选择</option>
      <option v-for="item in DEACTIVATE_REASON_CODES" :key="item.code" :value="item.code">
        {{ item.label }}
      </option>
    </select>
  </label>

  <label class="field">
    <span>停用原因说明（至少 5 个字）</span>
    <textarea
      v-model="form.reason"
      class="textarea"
      rows="3"
      placeholder="例：商户营业执照已注销，需停止收款并走注销流程"
      @blur="touched = true"
    />
  </label>
  <p v-if="reasonTooShort" class="field-error">停用原因至少 5 个字</p>

  <label class="check">
    <input v-model="form.inTransitConfirmed" type="checkbox" />
    <span>
      我已按上方清单到渠道侧逐项核对在途交易、未结退款、待结算与绑定关系，
      并知悉停用不影响存续单据收敛、退款/对账/查询/结算仍可用。
    </span>
  </label>

  <p v-if="props.submitted" class="success" role="status">
    申请已提交，申请单号 <strong class="mono">{{ props.submitted.op_no }}</strong>。
    {{ props.submitted.note }}
  </p>

  <p v-if="props.submitError" class="alert" role="alert">{{ props.submitError }}</p>

  <div class="actions">
    <button type="button" class="primary" :disabled="!canSubmit" @click="submit">
      {{ props.submitting ? '提交中…' : '提交停用申请' }}
    </button>
    <span v-if="blockHint" class="actions__hint">{{ blockHint }}</span>
  </div>

  <p class="hint">提交后商户状态不会立即改变；平台审批通过后才执行停用。</p>
</template>

<style scoped>
.static {
  padding: 7px 10px;
  color: var(--ink-2);
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.textarea {
  padding: 7px 10px;
  font-family: inherit;
  font-size: var(--text-body);
  line-height: 1.6;
  resize: vertical;
}

.field-error {
  margin: -4px 0 8px;
  color: var(--down);
  font-size: var(--text-label);
}

.check {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  padding: 10px 12px;
  margin-bottom: 12px;
  color: var(--ink-2);
  font-size: var(--text-body);
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.check input {
  margin-top: 2px;
}

.actions {
  display: flex;
  gap: 12px;
  align-items: center;
}

.primary {
  height: 34px;
  padding: 0 18px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.primary:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.actions__hint {
  color: var(--warn);
  font-size: var(--text-label);
}

.success {
  padding: 10px 12px;
  margin: 10px 0 0;
  color: var(--up);
  font-size: var(--text-body);
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.alert {
  padding: 10px 12px;
  margin: 10px 0 0;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.mono {
  font-family: var(--font-mono);
}
</style>
