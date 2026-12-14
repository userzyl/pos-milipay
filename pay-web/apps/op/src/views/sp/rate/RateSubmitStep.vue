<script setup lang="ts">
/**
 * 第 3 步：提交审批（需求 §5.7.3、§5.7.6）。
 *
 * 这一步的核心提示是"审批通过 ≠ 生效"：很多系统把两者合成一个按钮，
 * 于是用户以为点完就生效了，第二天发现订单还是旧费率。
 *
 * 紧急调价（立即生效）是唯一能跳过"次日 00:00"的通道，
 * 因此必须**双人确认 + 原因必填**，且原因太短直接拦住。
 */
const props = defineProps<{
  busy: boolean
  canSubmit: boolean
}>()

const emit = defineEmits<{ submit: [] }>()

const basisNo = defineModel<string>('basisNo', { required: true })
const effectiveTime = defineModel<'IMMEDIATE' | 'NEXT_DAY'>('effectiveTime', { required: true })
const urgent = defineModel<boolean>('urgent', { required: true })
const urgentReason = defineModel<string>('urgentReason', { required: true })
</script>

<template>
  <section class="step">
    <h4 class="step__title">
      <span class="step__no">3</span>提交审批
      <span class="step__hint">审批通过 ≠ 生效，还需第 4 步执行</span>
    </h4>
    <div class="step__body">
      <div class="form-grid">
        <label class="field">
          <span>费率确认书编号（必填）</span>
          <input v-model="basisNo" placeholder="如 FC-2026-1208" />
        </label>
        <label class="field">
          <span>生效时点</span>
          <select v-model="effectiveTime">
            <option value="NEXT_DAY">次日 00:00 生效（常规）</option>
            <option value="IMMEDIATE">立即生效（紧急，须双人确认）</option>
          </select>
        </label>
      </div>

      <label class="check">
        <input v-model="urgent" type="checkbox" />
        <span>标为紧急调价（立即生效，须双人确认并记录原因）</span>
      </label>

      <label v-if="urgent" class="field">
        <span>紧急原因（至少 4 个字）</span>
        <input v-model="urgentReason" placeholder="如：客户投诉费率错误，需当日纠正" />
      </label>

      <button type="button" class="button" :disabled="!canSubmit" @click="emit('submit')">
        {{ props.busy ? '提交中' : '提交调价申请' }}
      </button>
      <p v-if="!props.canSubmit && basisNo.trim().length === 0" class="hint">
        必须填写费率确认书编号后才能提交——这是调价的合规依据。
      </p>
    </div>
  </section>
</template>

<style scoped>
.step {
  padding: var(--space-3) var(--space-4) var(--space-4);
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.step__title {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label);
}

.step__no {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  background: var(--bg);
  border-radius: var(--radius-pill);
}

.step__hint {
  margin-left: auto;
  color: var(--ink-3);
  font-weight: 400;
  font-size: var(--text-label-sm);
}

.step__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  align-items: flex-start;
}

.check {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  color: var(--ink-2);
  font-size: var(--text-body);
}

.check input {
  width: 16px;
  height: 16px;
  accent-color: var(--accent);
}

.hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.button {
  height: 32px;
  padding: 0 var(--space-4);
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
</style>
