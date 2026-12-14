<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { LoginView, ForgotPasswordDialog, type LoginFormValues } from '@pos-web/ui'
import { appConfig } from '@/app-config'
import { session } from '@/stores/instance'

const auth = session().auth
const route = useRoute()
const router = useRouter()
const loading = ref(false)
const error = ref('')
const forgotOpen = ref(false)

function toErrorMessage(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '登录失败，请稍后重试'
}

async function onSubmit(payload: LoginFormValues): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    await auth.login(payload)
    const redirect =
      typeof route.query.redirect === 'string' ? route.query.redirect : appConfig.base
    await router.replace(redirect)
  } catch (caught) {
    error.value = toErrorMessage(caught)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <LoginView
    :title="appConfig.title"
    eyebrow="登录"
    subtitle="渠道、服务商、商户、交易、资金与治理的统一控制台"
    :points="[
      '渠道、号源与路由统一管理',
      '交易、结算、对账差异可追到单笔',
      '权限按数据域裁剪，操作全程留痕'
    ]"
    :loading="loading"
    :error="error"
    @submit="onSubmit"
    @forgot="forgotOpen = true"
  />
  <ForgotPasswordDialog
    :open="forgotOpen"
    :on-send="auth.forgotSend"
    :on-confirm="auth.forgotConfirm"
    :on-reset="auth.forgotReset"
    @close="forgotOpen = false"
    @done="forgotOpen = false"
  />
</template>
