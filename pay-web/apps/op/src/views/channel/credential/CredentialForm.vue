<script setup lang="ts">
import { reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { submitCredential } from '@/api/credential'

/**
 * 新增 / 轮换凭证表单（`CredentialsView` 子组件，需求 §4.12）。
 *
 * 两处设计不可改：
 * 1. **明文只上行一次**——输入框 type=password，提交后立刻清空，
 *    回包只取末 4 位。页面任何地方都不回显明文；
 * 2. **提交 ≠ 生效**——提交后是 `PENDING_ACTIVATE`，激活是独立动作、独立权限。
 *    并存 ≥ 7 天是回退窗口，跳过它等于把切换风险拉满。
 */
const emit = defineEmits<{
  done: [message: string]
  cancel: []
  failed: [message: string]
}>()

const form = reactive({
  channel_code: 'WXPAY',
  source_no: '',
  credential_type: 'APIV3_KEY',
  secret: ''
})
const busy = ref(false)
const localError = ref('')

async function submit(): Promise<void> {
  localError.value = ''
  if (!form.channel_code || !form.source_no.trim()) {
    localError.value = '渠道与号源必填'
    return
  }
  if (form.secret.trim().length < 8) {
    localError.value = '密钥 / 证书内容至少 8 位'
    return
  }
  busy.value = true
  try {
    const result = await submitCredential(
      {
        channel_code: form.channel_code,
        source_no: form.source_no.trim(),
        credential_type: form.credential_type,
        secret: form.secret.trim()
      },
      createIdempotencyKey()
    )
    form.secret = ''
    emit(
      'done',
      `凭证 ${result.credential_no} 已写入并加密存储，序列号末 4 位 ${result.serial_mask}。${result.notice}`
    )
  } catch (caught) {
    emit('failed', describeRequestError(caught))
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <form class="card" @submit.prevent="submit">
    <h2 class="card__title">新增 / 轮换凭证</h2>
    <p class="card__note">
      提交后状态为「待激活」，需另一步激活才切流。新凭证与旧凭证并存 ≥ 7 天，出问题可回退。
    </p>

    <p v-if="localError" class="alert" role="alert">{{ localError }}</p>

    <div class="grid">
      <label class="field">
        <span>渠道</span>
        <select v-model="form.channel_code">
          <option value="WXPAY">微信支付</option>
          <option value="ALIPAY">支付宝</option>
          <option value="UNIONPAY">银联·银行</option>
        </select>
      </label>
      <label class="field">
        <span>号源</span>
        <input v-model="form.source_no" placeholder="如 A-001" />
      </label>
      <label class="field">
        <span>凭证类型</span>
        <select v-model="form.credential_type">
          <option value="APIV3_KEY">APIv3 密钥</option>
          <option value="PLATFORM_CERT">平台证书</option>
          <option value="APPAUTH_TOKEN">应用授权令牌</option>
        </select>
      </label>
      <label class="field">
        <span>密钥 / 证书内容（只上行一次，不回显）</span>
        <input v-model="form.secret" type="password" placeholder="至少 8 位" />
      </label>
    </div>

    <footer class="actions">
      <button type="submit" class="button" :disabled="busy">
        {{ busy ? '提交中…' : '提交（待激活）' }}
      </button>
      <button type="button" class="button is-ghost" @click="emit('cancel')">取消</button>
    </footer>
  </form>
</template>

<style scoped>
.card {
  padding: var(--space-4) var(--space-5);
  margin-bottom: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.card__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.card__note {
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.grid {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
}

.alert {
  padding: var(--space-2) var(--space-3);
  margin-bottom: var(--space-3);
  color: var(--down);
  font-size: var(--text-label);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.actions {
  display: flex;
  gap: var(--space-2);
  margin-top: var(--space-3);
}
</style>
