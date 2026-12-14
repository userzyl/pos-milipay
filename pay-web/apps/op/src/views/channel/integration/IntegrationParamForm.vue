<script setup lang="ts">
import { reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { submitParamChange, type IntegrationParam, type ParamChangeResult } from '@/api/integration'

/**
 * 接口配置变更表单（需求 §4.10.1、08 §8.3）。
 *
 * 页面上没有「保存」，因为生产接口配置不允许运营直接改——只有「提交变更审批」。
 * 两条前端必须自己拦的规则：
 * 1. **回调必须 HTTPS**：HTTP 回调会被中间人篡改，攻击者可伪造"支付成功"通知；
 * 2. **变更原因必填**：审批要有依据，事后能追到"为什么改"。
 *
 * 提交后文案只写"已提交审批"：回包是 `PENDING_APPROVAL` 而不是新配置，
 * 写"保存成功"会让运营以为已经生效（08 §8.3 明确禁止）。
 */
const props = defineProps<{ param: IntegrationParam; busy: boolean }>()
const emit = defineEmits<{
  submitted: [result: ParamChangeResult]
  busyChange: [value: boolean]
  cancel: []
}>()

const form = reactive({
  notify_url: props.param.notify_url,
  timeout_ms: props.param.timeout_ms,
  retry_times: props.param.retry_times,
  reason: ''
})
const formError = ref('')

async function onSubmit(): Promise<void> {
  if (props.busy) return
  formError.value = ''
  const url = form.notify_url.trim()
  if (!url) {
    formError.value = '回调地址必填：没有回调地址，渠道的支付结果通知无处可送'
    return
  }
  // 前端拦一次：HTTP 明文回调可被中间人改写结果，等于把"成功/失败"的判定权交给链路。
  if (!/^https:\/\//i.test(url)) {
    formError.value =
      '回调地址必须使用 HTTPS：HTTP 回调会被中间人篡改，攻击者可以伪造「支付成功」通知。请改用 https:// 开头的地址。'
    return
  }
  if (form.reason.trim().length < 4) {
    formError.value = '变更原因至少 4 个字：接口配置变更要留审批依据，事后能追到「为什么改」'
    return
  }
  emit('busyChange', true)
  try {
    const result = await submitParamChange(
      {
        source_no: props.param.source_no,
        notify_url: url,
        timeout_ms: form.timeout_ms,
        retry_times: form.retry_times,
        reason: form.reason.trim()
      },
      createIdempotencyKey()
    )
    form.reason = ''
    emit('submitted', result)
  } catch (caught) {
    formError.value = describeRequestError(caught)
  } finally {
    emit('busyChange', false)
  }
}
</script>

<template>
  <form class="param-form" @submit.prevent="onSubmit">
    <p class="param-form__note">
      提交后状态为「待审批」，<strong>不会立即生效</strong>。生效时点可选「立即 / 次日 00:00」，
      且变更前需通过沙箱连通性自检（§4.10.1）。
    </p>
    <div class="form-grid is-inline">
      <label class="field is-wide">
        <span>回调地址（必须 HTTPS）</span>
        <input v-model="form.notify_url" type="url" placeholder="https://pay.example.com/v1/callback" />
      </label>
      <label class="field">
        <span>超时（毫秒）</span>
        <input v-model.number="form.timeout_ms" type="number" min="1000" step="500" />
      </label>
      <label class="field">
        <span>重试次数</span>
        <input v-model.number="form.retry_times" type="number" min="0" max="10" />
      </label>
      <label class="field is-wide">
        <span>变更原因（必填，写进审批单）</span>
        <input v-model="form.reason" placeholder="如 回调域名迁到新网关" />
      </label>
    </div>
    <p v-if="formError" class="param-form__error" role="alert">{{ formError }}</p>
    <div class="param-form__actions">
      <button type="submit" class="button" :disabled="busy">
        {{ busy ? '提交中…' : '提交变更审批' }}
      </button>
      <button type="button" class="button is-ghost" @click="emit('cancel')">取消</button>
    </div>
  </form>
</template>

<style scoped>
.param-form {
  padding-top: var(--space-3);
  margin-top: var(--space-3);
  border-top: 1px solid var(--border);
}

.param-form__note {
  margin: 0 0 var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.param-form__note strong {
  color: var(--warn);
  font-weight: 600;
}

.field.is-wide {
  grid-column: 1 / -1;
}

.param-form__error {
  padding: var(--space-2) var(--space-3);
  margin: var(--space-2) 0 0;
  color: var(--down);
  font-size: var(--text-label);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.param-form__actions {
  display: flex;
  gap: var(--space-2);
  margin-top: var(--space-3);
}
</style>
