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
    subtitle="今日收款、交易与退款、对账结算、门店设备"
    :points="[
      '今日收款与异常待办一屏掌握',
      '退款、对账、结算与发票自助处理',
      '多门店、终端与员工权限统一管理'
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
