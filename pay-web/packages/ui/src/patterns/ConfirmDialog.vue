<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import PayDrawer from '../components/PayDrawer.vue'

/**
 * 分级确认弹窗（规范 §6.4）。
 *
 * 四级形态**不是"越来越难点的按钮"，而是四种不同的安全机制**：
 *    L1 普通确认      —— 一键可逆（门店停用、终端解绑）
 *    L2 输入名称确认  —— 必须逐字输入实体名/单号（停用号源、注销商户）
 *    L3 双人复核      —— 提交后进"待复核"，由另一自然人确认（划付、调账）
 *    L4 双人复核+审批单 —— L3 + 关联审批单号（超额退款、注销、退保证金）
 *
 * 统一要求：
 *   - 确认按钮的文案是**动词**（"停用"而不是"确定"）；
 *   - 后果必须写成一句人话（`consequence`）；
 *   - 影响面来自**服务端预检**（`impact`），不是前端拼；
 *   - 危险级（L2 以上）用 `danger-solid` 实底，与普通确认在视觉上分开。
 */
export type ConfirmLevel = 1 | 2 | 3 | 4

const props = withDefaults(
  defineProps<{
    open: boolean
    level?: ConfirmLevel
    title: string
    /** 后果：一句话，动作用动词，对象写全名。 */
    consequence?: string
    /** 影响面条目（服务端预检返回）。L2 起缺一不可。 */
    impact?: readonly string[]
    /** L2：需要逐字输入的实体名/单号。 */
    confirmText?: string
    /** 确认按钮文案（动词）。 */
    confirmLabel?: string
    cancelLabel?: string
    /** 提交中禁用并保留原文。 */
    submitting?: boolean
  }>(),
  {
    level: 1,
    consequence: '',
    impact: () => [],
    confirmText: '',
    confirmLabel: '确认',
    cancelLabel: '取消',
    submitting: false
  }
)

const emit = defineEmits<{
  close: []
  confirm: [payload: { readonly input: string; readonly approvalNo: string }]
}>()

const input = ref('')
/** L4：关联审批单号。 */
const approvalNo = ref('')

watch(
  () => props.open,
  (open) => {
    if (open) {
      input.value = ''
      approvalNo.value = ''
    }
  }
)

/** L2/L4 的"输入正确才可点确认"：逐字比较，忽略首尾空白但区分大小写。 */
const inputOk = computed(() => {
  if (props.level < 2) return true
  if (!props.confirmText) return true
  return input.value.trim() === props.confirmText.trim()
})

const approvalOk = computed(() => {
  if (props.level < 4) return true
  return approvalNo.value.trim().length >= 4
})

const canConfirm = computed(() => inputOk.value && approvalOk.value && !props.submitting)

const danger = computed(() => props.level >= 2)

function submit(): void {
  if (!canConfirm.value) return
  emit('confirm', { input: input.value.trim(), approvalNo: approvalNo.value.trim() })
}
</script>

<template>
  <PayDrawer :open="open" :title="title" width="sm" @close="emit('close')">
    <div class="confirm">
      <p v-if="consequence" class="confirm__consequence">{{ consequence }}</p>

      <ul v-if="impact.length > 0" class="confirm__impact">
        <li v-for="line in impact" :key="line">{{ line }}</li>
      </ul>

      <!-- L2：逐字输入 -->
      <label v-if="level === 2 || level === 4" class="confirm__field">
        <span class="confirm__field-label">
          请输入 <strong>{{ confirmText }}</strong> 以确认
        </span>
        <input
          v-model="input"
          type="text"
          class="confirm__input"
          :class="{ 'is-invalid': input.length > 0 && !inputOk }"
          autocomplete="off"
          :aria-invalid="input.length > 0 && !inputOk"
        />
      </label>

      <!-- L3 / L4：双人复核说明 -->
      <p v-if="level >= 3" class="confirm__review">
        提交后进入<strong>待复核</strong>，需由另一自然人确认，本页不会立即生效。
      </p>

      <!-- L4：审批单号 -->
      <label v-if="level === 4" class="confirm__field">
        <span class="confirm__field-label">关联审批单号</span>
        <input
          v-model="approvalNo"
          type="text"
          class="confirm__input"
          placeholder="如 APR20261214001"
          autocomplete="off"
        />
      </label>
    </div>

    <template #footer>
      <div class="confirm__footer">
        <button type="button" class="button is-ghost" :disabled="submitting" @click="emit('close')">
          {{ cancelLabel }}
        </button>
        <button
          type="button"
          class="button"
          :class="danger ? 'is-danger-solid' : ''"
          :disabled="!canConfirm"
          :aria-busy="submitting ? 'true' : undefined"
          @click="submit"
        >
          <span v-if="submitting" class="confirm__spinner" aria-hidden="true" />
          {{ confirmLabel }}
        </button>
      </div>
    </template>
  </PayDrawer>
</template>

<style scoped>
.confirm {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

/* 后果句：14px 正文、ink-1——它是用户唯一必须读懂的一句 */
.confirm__consequence {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body);
  line-height: 1.65;
}

/* 影响面：左 3px 警告条 + 软底，与后果句分开读 */
.confirm__impact {
  padding: var(--space-3) var(--space-3) var(--space-3) var(--space-4);
  margin: 0;
  color: var(--warn);
  font-size: var(--text-label-sm);
  line-height: 1.75;
  list-style: none;
  background: var(--warn-soft);
  border-left: 3px solid var(--warn);
  border-radius: var(--radius-sm);
}

.confirm__impact li::before {
  margin-right: 6px;
  content: '·';
}

.confirm__field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.confirm__field-label {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.confirm__field-label strong {
  color: var(--ink-1);
  font-family: var(--font-mono);
  font-weight: var(--weight-semibold);
}

.confirm__input {
  height: 36px;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: var(--font-mono);
  font-size: var(--text-body-sm);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out);
}

.confirm__input:focus {
  border-color: var(--accent);
  outline: none;
  box-shadow: var(--ring-focus);
}

.confirm__input.is-invalid {
  border-color: var(--down);
  box-shadow: 0 0 0 3px var(--down-soft);
}

.confirm__review {
  margin: 0;
  color: var(--info);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}

.confirm__footer {
  display: flex;
  gap: var(--space-2);
  justify-content: flex-end;
  width: 100%;
}

.confirm__spinner {
  width: 12px;
  height: 12px;
  border: 1.5px solid currentcolor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: confirm-spin 800ms linear infinite;
}

@keyframes confirm-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .confirm__spinner {
    animation: none;
  }
}
</style>
