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
    subtitle="自有商户号签约、交易与独立结算，对服务商不可见"
    :points="['自有商户号与应用独立管理', '交易与结算不经过服务商', '对账差异按支付单逐笔核查']"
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
