<script setup lang="ts">
import { reactive, ref } from 'vue'

/** 直连退款申请表单；只收集字段，提交由页面执行。 */
withDefaults(defineProps<{ saving?: boolean }>(), { saving: false })
const emit = defineEmits<{
  submit: [payload: { pay_no: string; out_refund_no: string; amount: number; reason_code?: string }]
  cancel: []
}>()

const form = reactive({ pay_no: '', out_refund_no: '', amount: '', reason_code: '' })
const localError = ref('')

function onSubmit(): void {
  const amount = Number(form.amount)
  if (!form.pay_no.trim() || !form.out_refund_no.trim()) {
    localError.value = '支付单号与外部退款单号必填'
    return
  }
  if (!Number.isSafeInteger(amount) || amount <= 0) {
    localError.value = '退款金额必须是大于 0 的整数分'
    return
  }
  localError.value = ''
  emit('submit', {
    pay_no: form.pay_no.trim(),
    out_refund_no: form.out_refund_no.trim(),
    amount,
    reason_code: form.reason_code.trim() || undefined
  })
}
</script>

<template>
  <form class="refund-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="error" role="alert">{{ localError }}</p>
    <label class="field"><span>支付单号</span><input v-model="form.pay_no" /></label>
    <label class="field"><span>外部退款单号</span><input v-model="form.out_refund_no" /></label>
    <label class="field"
      ><span>退款金额（分）</span><input v-model="form.amount" inputmode="numeric"
    /></label>
    <label class="field"
      ><span>原因码</span><input v-model="form.reason_code" placeholder="可选"
    /></label>
    <button type="submit" class="primary-button" :disabled="saving">提交退款</button>
    <button type="button" class="link-button" @click="emit('cancel')">取消</button>
  </form>
</template>

<style scoped>
.refund-form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.field input {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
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

.error {
  flex-basis: 100%;
  margin: 0;
  color: var(--pay-color-danger);
}
</style>
