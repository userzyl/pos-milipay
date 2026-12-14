<script setup lang="ts">
import { reactive, ref } from 'vue'

/**
 * 找回密码对话框（§3.11.5）。
 *
 * 三步：短信验证码 → 身份复核（平台岗需第二管理员审批人）→ 新密码。
 * 组件只做收集与展示，HTTP 由调用方通过函数 prop 注入，避免 UI 包依赖具体端。
 */
const props = defineProps<{
  open: boolean
  onSend: (payload: { tenant_code: string; account: string; mobile: string }) => Promise<{
    masked_mobile: string
    dev_code?: string
  }>
  onConfirm: (payload: {
    tenant_code: string
    account: string
    approver?: string
    code: string
  }) => Promise<{ request_no: string; token: string }>
  onReset: (token: string, newPassword: string) => Promise<void>
}>()

const emit = defineEmits<{ close: []; done: [] }>()

const step = ref<1 | 2 | 3>(1)
const loading = ref(false)
const error = ref('')
const notice = ref('')
const form = reactive({
  tenant_code: '',
  account: '',
  mobile: '',
  approver: '',
  code: '',
  new_password: '',
  confirm_password: ''
})
const token = ref('')

async function send(): Promise<void> {
  error.value = ''
  if (!form.tenant_code.trim() || !form.account.trim() || !form.mobile.trim()) {
    error.value = '请填写租户编码、账号与手机号'
    return
  }
  loading.value = true
  try {
    const result = await props.onSend({
      tenant_code: form.tenant_code.trim(),
      account: form.account.trim(),
      mobile: form.mobile.trim()
    })
    notice.value = result.dev_code
      ? `验证码已下发到 ${result.masked_mobile}（调试码 ${result.dev_code}）`
      : `验证码已下发到 ${result.masked_mobile}`
    step.value = 2
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '发送失败'
  } finally {
    loading.value = false
  }
}

async function confirm(): Promise<void> {
  error.value = ''
  if (!/^\d{6}$/.test(form.code.trim())) {
    error.value = '请输入 6 位验证码'
    return
  }
  loading.value = true
  try {
    const result = await props.onConfirm({
      tenant_code: form.tenant_code.trim(),
      account: form.account.trim(),
      approver: form.approver.trim() || undefined,
      code: form.code.trim()
    })
    token.value = result.token
    notice.value = `身份复核通过，重置令牌 15 分钟内有效（申请号 ${result.request_no}）`
    step.value = 3
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '验证失败'
  } finally {
    loading.value = false
  }
}

async function reset(): Promise<void> {
  error.value = ''
  if (form.new_password !== form.confirm_password) {
    error.value = '两次输入的新密码不一致'
    return
  }
  loading.value = true
  try {
    await props.onReset(token.value, form.new_password)
    notice.value = '密码已重置，请使用新密码登录'
    emit('done')
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '重置失败'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div v-if="open" class="pay-forgot__mask" role="dialog" aria-modal="true" aria-label="找回密码">
    <div class="pay-forgot__panel">
      <header class="pay-forgot__head">
        <h2>找回密码</h2>
        <button type="button" class="pay-forgot__close" aria-label="关闭" @click="emit('close')">
          ×
        </button>
      </header>

      <p v-if="error" class="pay-forgot__error" role="alert">{{ error }}</p>
      <p v-else-if="notice" class="pay-forgot__notice">{{ notice }}</p>

      <div v-if="step === 1" class="pay-forgot__form">
        <label>租户编码<input v-model="form.tenant_code" autocomplete="organization" /></label>
        <label>账号<input v-model="form.account" autocomplete="username" /></label>
        <label>绑定手机号<input v-model="form.mobile" inputmode="tel" /></label>
        <button type="button" :disabled="loading" @click="send">发送验证码</button>
      </div>

      <div v-else-if="step === 2" class="pay-forgot__form">
        <label>短信验证码<input v-model="form.code" inputmode="numeric" maxlength="6" /></label>
        <label>
          第二管理员审批人（平台岗必填）
          <input v-model="form.approver" placeholder="非平台账号可留空" />
        </label>
        <button type="button" :disabled="loading" @click="confirm">验证并获取重置令牌</button>
      </div>

      <div v-else class="pay-forgot__form">
        <label
          >新密码<input v-model="form.new_password" type="password" autocomplete="new-password"
        /></label>
        <label>
          确认新密码
          <input v-model="form.confirm_password" type="password" autocomplete="new-password" />
        </label>
        <button type="button" :disabled="loading" @click="reset">重置密码</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.pay-forgot__mask {
  position: fixed;
  inset: 0;
  z-index: 50;
  display: grid;
  place-items: center;
  background: var(--scrim);
  backdrop-filter: blur(6px) saturate(1.1);
}

.pay-forgot__panel {
  position: relative;
  width: min(400px, 92vw);
  padding: 26px;
  overflow: hidden;
  background: var(--glass-bg-strong);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--shadow-3),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(24px) saturate(1.4);
}

.pay-forgot__panel::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
}

.pay-forgot__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.pay-forgot__head h2 {
  margin: 0;
  color: var(--ink-1);
  font-size: 16px;
}

.pay-forgot__close {
  color: var(--ink-3);
  font-size: 20px;
  background: none;
  border: 0;
  cursor: pointer;
}

.pay-forgot__form {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 16px;
}

.pay-forgot__form label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
}

.pay-forgot__form input {
  height: 36px;
  padding: 0 10px;
  color: var(--ink-1);
  font: inherit;
  background: var(--bg);
  border: 1px solid var(--border-strong, #ccd);
  border-radius: 8px;
}

.pay-forgot__form button {
  height: 38px;
  color: var(--on-accent);
  font: inherit;
  font-weight: 600;
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 0;
  border-radius: 8px;
  box-shadow: 0 10px 22px var(--accent-soft);
  cursor: pointer;
}

.pay-forgot__error {
  color: var(--down);
  font-size: 12px;
}

.pay-forgot__notice {
  color: var(--accent);
  font-size: 12px;
}
</style>
