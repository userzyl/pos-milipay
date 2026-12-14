<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { LoginFormValues } from '../types'

/**
 * 登录页壳（F11 §4.3）。
 *
 * 只收集账号与密码并通过事件交给端内页面；不直接发请求、不读写 Cookie。
 * 视觉 V5：左侧深场品牌叙事，右侧玻璃登录卡；紫青渐变光斑做氛围，
 * 四端靠 title/subtitle 区分，不复制第二份布局。
 */
const props = withDefaults(
  defineProps<{
    title: string
    eyebrow?: string
    subtitle?: string
    points?: readonly string[]
    tenantCode?: string
    loading?: boolean
    error?: string
  }>(),
  {
    eyebrow: '登录',
    subtitle: '',
    points: () => [],
    tenantCode: '',
    loading: false,
    error: ''
  }
)

const emit = defineEmits<{ submit: [payload: LoginFormValues]; forgot: [] }>()

const form = reactive<LoginFormValues>({
  tenant_code: props.tenantCode,
  account: '',
  password: '',
  mfa_code: ''
})
const localError = ref('')
const message = computed(() => props.error || localError.value)

function onSubmit(): void {
  localError.value = ''
  if (!form.tenant_code.trim() || !form.account.trim() || !form.password) {
    localError.value = '请填写租户编码、账号和密码'
    return
  }
  if (form.mfa_code && !/^\d{6}$/.test(form.mfa_code.trim())) {
    localError.value = '动态码为 6 位数字'
    return
  }
  emit('submit', {
    tenant_code: form.tenant_code.trim(),
    account: form.account.trim(),
    password: form.password,
    mfa_code: form.mfa_code?.trim() || undefined
  })
}
</script>

<template>
  <main class="pay-login">
    <div class="pay-login__blobs" aria-hidden="true">
      <span class="pay-login__blob is-violet" />
      <span class="pay-login__blob is-cyan" />
      <span class="pay-login__blob is-pink" />
    </div>

    <section class="pay-login__aside">
      <div class="pay-login__brand">
        <span class="pay-login__mark" aria-hidden="true">MP</span>
        <span class="pay-login__wordmark">管理控制台</span>
      </div>
      <div class="pay-login__pitch">
        <p v-if="eyebrow" class="pay-login__eyebrow">{{ eyebrow }}</p>
        <h1 class="pay-login__headline">{{ title }}</h1>
        <p v-if="subtitle" class="pay-login__tagline">{{ subtitle }}</p>
        <ul v-if="points.length > 0" class="pay-login__points">
          <li v-for="point in points" :key="point">{{ point }}</li>
        </ul>
      </div>
      <p class="pay-login__note">仅限授权账号访问 · 资金不经平台账户</p>
    </section>

    <section class="pay-login__panel">
      <div class="pay-login__card">
        <span class="pay-login__card-glow" aria-hidden="true" />
        <header class="pay-login__card-header">
          <h2 class="pay-login__card-title">账号登录</h2>
          <p class="pay-login__card-hint">使用平台分配的租户编码与子账号</p>
        </header>

        <p v-if="message" class="pay-login__alert" role="alert">{{ message }}</p>

        <form class="pay-login__form" @submit.prevent="onSubmit">
          <label class="pay-login__field">
            <span class="pay-login__label">租户编码</span>
            <input
              v-model="form.tenant_code"
              class="pay-login__input"
              placeholder="请输入租户编码"
              autocomplete="organization"
            />
          </label>
          <label class="pay-login__field">
            <span class="pay-login__label">账号</span>
            <input
              v-model="form.account"
              class="pay-login__input"
              placeholder="请输入账号"
              autocomplete="username"
            />
          </label>
          <label class="pay-login__field">
            <span class="pay-login__label">密码</span>
            <input
              v-model="form.password"
              class="pay-login__input"
              type="password"
              placeholder="请输入密码"
              autocomplete="current-password"
            />
          </label>
          <label class="pay-login__field">
            <span class="pay-login__label">动态码（已开启 MFA 必填）</span>
            <input
              v-model="form.mfa_code"
              class="pay-login__input"
              placeholder="6 位 TOTP 动态码"
              inputmode="numeric"
              autocomplete="one-time-code"
              maxlength="6"
            />
          </label>
          <button type="submit" class="pay-login__submit" :disabled="loading">
            {{ loading ? '登录中' : '登录' }}
          </button>
        </form>

        <button type="button" class="pay-login__forgot" @click="emit('forgot')">忘记密码</button>

        <p class="pay-login__footnote">
          平台岗强制 TOTP；忘记密码可走短信验证找回，平台岗需第二管理员审批。
        </p>
      </div>
    </section>
  </main>
</template>

<style scoped>
.pay-login {
  position: relative;
  display: grid;
  min-height: 100dvh;
  overflow: hidden;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  background-color: var(--page);
  isolation: isolate;
}

/* 渐变光斑：紫 / 青 / 粉三团，conic + blur 形成流动感，不拦截交互 */
.pay-login__blobs {
  position: absolute;
  inset: 0;
  z-index: 0;
  overflow: hidden;
  pointer-events: none;
}

.pay-login__blob {
  position: absolute;
  display: block;
  border-radius: 50%;
  filter: blur(90px);
  opacity: 0.55;
  animation: pay-login-float 16s var(--ease-out) infinite alternate;
}

.pay-login__blob.is-violet {
  top: -14%;
  left: -8%;
  width: 46vw;
  height: 46vw;
  background: radial-gradient(circle, rgb(124 92 255 / 76%), transparent 68%);
}

.pay-login__blob.is-cyan {
  top: 24%;
  right: -12%;
  width: 40vw;
  height: 40vw;
  background: radial-gradient(circle, rgb(34 211 238 / 66%), transparent 68%);
  animation-delay: -6s;
}

.pay-login__blob.is-pink {
  bottom: -18%;
  left: 28%;
  width: 38vw;
  height: 38vw;
  background: radial-gradient(circle, rgb(255 110 196 / 48%), transparent 70%);
  animation-delay: -11s;
}

.pay-login__aside {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 44px 48px;
  overflow: hidden;
  color: #f2f6ff;
  background:
    radial-gradient(90% 70% at 8% 2%, rgb(34 211 238 / 22%), transparent 58%),
    radial-gradient(80% 60% at 94% 98%, rgb(124 92 255 / 26%), transparent 62%),
    linear-gradient(160deg, rgb(18 23 45 / 88%) 0%, rgb(9 12 26 / 94%) 64%, rgb(6 8 18 / 96%) 100%);
  border-right: 1px solid rgb(255 255 255 / 10%);
  backdrop-filter: blur(18px) saturate(1.3);
}

/* 细网格：给深场一点“机房”质感，只在品牌侧出现 */
.pay-login__aside::after {
  position: absolute;
  inset: 0;
  content: '';
  background-image:
    linear-gradient(rgb(255 255 255 / 5%) 1px, transparent 1px),
    linear-gradient(90deg, rgb(255 255 255 / 5%) 1px, transparent 1px);
  background-size: 56px 56px;
  mask-image: radial-gradient(80% 60% at 20% 10%, #000 20%, transparent 75%);
}

.pay-login__brand,
.pay-login__pitch,
.pay-login__note {
  position: relative;
  z-index: 1;
}

.pay-login__brand {
  display: flex;
  gap: 12px;
  align-items: center;
}

.pay-login__mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  color: #fff;
  font-weight: 700;
  font-size: 11px;
  letter-spacing: 0.02em;
  background: var(--brand-gradient);
  border-radius: 11px;
  box-shadow:
    0 0 0 1px rgb(255 255 255 / 20%),
    0 12px 30px rgb(124 92 255 / 42%);
}

.pay-login__wordmark {
  color: #f2f6ff;
  font-weight: 650;
  font-size: 14px;
  letter-spacing: 0.01em;
}

.pay-login__pitch {
  max-width: 30rem;
  margin: 48px 0;
}

.pay-login__eyebrow {
  display: inline-block;
  padding: 3px 10px;
  margin: 0 0 14px;
  color: #d9d5ff;
  font-weight: 600;
  font-size: 11px;
  letter-spacing: 0.2em;
  text-transform: uppercase;
  background: rgb(124 92 255 / 22%);
  border: 1px solid rgb(255 255 255 / 14%);
  border-radius: var(--radius-pill);
}

.pay-login__headline {
  margin: 0;
  color: #f7f9ff;
  font-weight: 650;
  font-size: clamp(26px, 2.6vw, 36px);
  line-height: 1.22;
  letter-spacing: -0.02em;
}

.pay-login__tagline {
  margin: 16px 0 0;
  color: rgb(226 233 248 / 82%);
  font-size: 14px;
  line-height: 1.75;
}

.pay-login__points {
  padding: 0;
  margin: 30px 0 0;
  list-style: none;
  border-top: 1px solid rgb(255 255 255 / 12%);
}

.pay-login__points li {
  position: relative;
  padding: 13px 0 13px 18px;
  color: rgb(226 233 248 / 86%);
  font-size: 13px;
  border-bottom: 1px solid rgb(255 255 255 / 12%);
}

.pay-login__points li::before {
  position: absolute;
  top: 20px;
  left: 2px;
  width: 6px;
  height: 6px;
  content: '';
  background: var(--brand-gradient);
  border-radius: 50%;
  box-shadow: 0 0 10px rgb(34 211 238 / 70%);
}

.pay-login__note {
  margin: 0;
  color: rgb(200 209 232 / 60%);
  font-size: 12px;
  letter-spacing: 0.04em;
}

/* ── 右侧玻璃登录卡 ─────────────────────────────────────── */
.pay-login__panel {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 44px 24px;
}

.pay-login__card {
  position: relative;
  width: 100%;
  max-width: 384px;
  padding: 30px 28px 26px;
  overflow: hidden;
  background: var(--glass-bg-strong);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow:
    var(--glass-shadow),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(24px) saturate(1.5);
  animation: pay-login-card-in var(--dur-slow) var(--ease-out) both;
}

/* 卡片顶沿 2px 品牌渐变 */
.pay-login__card::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
}

.pay-login__card-glow {
  position: absolute;
  top: -120px;
  right: -100px;
  width: 240px;
  height: 240px;
  pointer-events: none;
  background: radial-gradient(circle, var(--glow-1), transparent 66%);
  border-radius: 50%;
}

.pay-login__card-header {
  position: relative;
  margin-bottom: 22px;
}

.pay-login__card-title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: 19px;
  letter-spacing: -0.01em;
}

.pay-login__card-hint {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: 12px;
}

.pay-login__alert {
  padding: 8px 12px;
  margin: 0 0 16px;
  color: var(--down);
  font-size: 12px;
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.pay-login__form {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.pay-login__field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.pay-login__label {
  color: var(--ink-2);
  font-weight: 500;
  font-size: 12px;
}

.pay-login__input {
  height: 38px;
  padding: 0 12px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: 13px;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-login__input::placeholder {
  color: var(--ink-4);
}

.pay-login__input:focus-visible {
  background: var(--panel-3);
  border-color: var(--accent);
  outline: none;
  box-shadow: 0 0 0 3px var(--focus-ring);
}

.pay-login__submit {
  height: 40px;
  margin-top: 6px;
  color: var(--on-accent);
  font-family: inherit;
  font-weight: 650;
  font-size: 13px;
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 0;
  border-radius: var(--radius-sm);
  box-shadow:
    0 14px 30px var(--accent-soft),
    inset 0 1px 0 rgb(255 255 255 / 24%);
  cursor: pointer;
  transition:
    filter var(--dur-fast) var(--ease-out),
    transform var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out);
}

.pay-login__submit:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.pay-login__submit:hover:not(:disabled) {
  filter: brightness(1.08);
  box-shadow: 0 18px 38px var(--accent-soft);
  transform: translateY(-1px);
}

.pay-login__submit:active:not(:disabled) {
  transform: scale(0.985);
}

.pay-login__footnote {
  margin: 18px 0 0;
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.6;
}

.pay-login__forgot {
  padding: 0;
  margin-top: 12px;
  color: var(--accent);
  font-family: inherit;
  font-size: 12px;
  background: none;
  border: 0;
  cursor: pointer;
}

.pay-login__forgot:hover {
  color: var(--accent-hover);
  text-decoration: underline;
}

@keyframes pay-login-float {
  from {
    transform: translate3d(0, 0, 0) scale(1);
  }

  to {
    transform: translate3d(2%, 3%, 0) scale(1.06);
  }
}

@keyframes pay-login-card-in {
  from {
    opacity: 0;
    transform: translate3d(0, 14px, 0) scale(0.99);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@media (width <= 860px) {
  .pay-login {
    grid-template-columns: minmax(0, 1fr);
  }

  .pay-login__aside {
    gap: 24px;
    padding: 28px 24px;
    border-right: 0;
    border-bottom: 1px solid rgb(255 255 255 / 10%);
  }

  .pay-login__pitch {
    margin: 8px 0 0;
  }

  .pay-login__points {
    display: none;
  }

  .pay-login__panel {
    padding: 28px 18px 40px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-login__blob,
  .pay-login__card {
    animation: none;
  }
}
</style>
