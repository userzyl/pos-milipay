import { PayModal } from '@pos-web/ui'
<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { saveMchApp, type MchAppRow } from '@/api/mch'
import { session } from '@/stores/instance'

/**
 * 子页二：对接配置（08 §4.1 表二 + 硬规则 2/3/4）。
 *
 * 硬规则落地：
 * - IP 白名单为空时保存按钮禁用并提示“为空即拒绝”，不靠接口兜底；
 * - 回调只收 HTTPS，指向本机/内网段直接拒绝并说明原因；
 * - sign_type 固定 HMAC_SHA256，本轮禁用切换，不展示 RSA2 公钥入口。
 */
const props = defineProps<{ apps: readonly MchAppRow[] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canWrite = auth.can('mch.app.write') && !readonly

const PRIVATE_HOST = /^(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/i
const IPV4_OR_CIDR = /^(\d{1,3}\.){3}\d{1,3}(\/\d{1,2})?$/

const form = reactive({ appId: '', notifyUrl: '', ipWhitelist: '', sceneCodes: '' })
const saving = ref(false)
const showForm = ref(false)
const result = ref('')
const failure = ref('')

const selected = computed(() => props.apps.find((app) => app.appId === form.appId) ?? null)

const ipRows = computed(() =>
  form.ipWhitelist
    .split(/[\s,，;；]+/)
    .map((item) => item.trim())
    .filter(Boolean)
)
const badIp = computed(() => ipRows.value.find((item) => !IPV4_OR_CIDR.test(item)) ?? '')
const httpsIssue = computed(() => {
  const url = form.notifyUrl.trim()
  if (!url) return ''
  if (!url.toLowerCase().startsWith('https://')) return '回调地址必须是 HTTPS'
  let host = ''
  try {
    host = new URL(url).hostname
  } catch {
    return '回调地址不是合法 URL'
  }
  if (PRIVATE_HOST.test(host)) return `回调地址指向内网或本机（${host}），平台无法回连，已拒绝`
  return ''
})
const blockedReason = computed(() => {
  if (!form.appId) return '先选择一个应用'
  if (ipRows.value.length === 0) return 'IP 白名单为空即拒绝：至少填一个来源 IP'
  if (badIp.value) return `IP 白名单格式不对：${badIp.value}`
  if (httpsIssue.value) return httpsIssue.value
  return ''
})
const canSubmit = computed(() => canWrite && !blockedReason.value && !saving.value)

watch(
  () => props.apps,
  (list) => {
    if (!form.appId && list.length > 0) form.appId = list[0]?.appId ?? ''
  },
  { immediate: true }
)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '保存失败，请稍后重试'
}

async function submit(): Promise<void> {
  if (!canSubmit.value) return
  saving.value = true
  failure.value = ''
  result.value = ''
  try {
    await saveMchApp(
      {
        appId: form.appId,
        notifyUrl: form.notifyUrl.trim(),
        ipWhitelist: ipRows.value.join(','),
        sceneCodes: form.sceneCodes.trim()
      },
      createIdempotencyKey()
    )
    result.value = `已保存应用 ${form.appId} 的回调与白名单。列表接口不回显这两项，实际生效值以平台记录为准。`
    showForm.value = false
  } catch (caught) {
    failure.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="config">
    <div class="pane__head">
      <p class="pane__title">回调与白名单</p>
      <button v-if="canWrite" type="button" class="button" @click="showForm = true">编辑对接配置</button>
    </div>
    <p class="hint">
      签名方式本轮固定 HMAC_SHA256，切换与 RSA2
      公钥入口不开放；通道证书、号源参数、路由规则不在本页。
    </p>

    <p v-if="result" class="page__info">{{ result }}</p>
    <p v-if="failure" class="page__error" role="alert">{{ failure }}</p>

    <PayModal
      :open="showForm && canWrite"
      title="编辑应用对接配置"
      width="md"
      @close="showForm = false"
    >
    <form class="form-grid" @submit.prevent="submit">
      <label class="field">
        <span>应用</span>
        <select v-model="form.appId">
          <option v-for="app in apps" :key="app.appId" :value="app.appId">
            {{ app.appName }}（{{ app.appId }}）
          </option>
        </select>
      </label>

      <label class="field">
        <span>签名方式</span>
        <input :value="selected?.signType || 'HMAC_SHA256'" disabled />
      </label>

      <label class="field field--wide">
        <span>回调地址</span>
        <input v-model="form.notifyUrl" placeholder="https://你的域名/notify" />
        <small v-if="httpsIssue" class="field__error">{{ httpsIssue }}</small>
      </label>

      <label class="field field--wide">
        <span>IP 白名单</span>
        <textarea
          v-model="form.ipWhitelist"
          rows="3"
          placeholder="逗号或换行分隔，如 203.0.113.8,203.0.113.0/24"
        />
        <small v-if="ipRows.length === 0" class="field__error">
          为空即拒绝：留空不会保存成功，请至少填一个来源 IP
        </small>
        <small v-else-if="badIp" class="field__error"
          >格式不对：{{ badIp }}（要 IPv4 或 CIDR）</small
        >
      </label>

      <label class="field field--wide">
        <span>场景编码</span>
        <input v-model="form.sceneCodes" placeholder="逗号分隔，可留空" />
      </label>

      <div class="form-actions">
        <button type="submit" class="button" :disabled="!canSubmit">
          {{ saving ? '保存中' : '保存配置' }}
        </button>
        <span v-if="blockedReason" class="blocked">{{ blockedReason }}</span>
      </div>
    </form>
    </PayModal>

    <p class="pane__title gap">密钥轮换</p>
    <p class="hint">
      轮换入口在「应用列表」每一行；轮换后新旧密钥并存，到期日与倒计时需以平台返回的有效期为准——
      当前列表接口未返回到期日，页面不虚构天数，到期前 3 天由平台通知管理员。
    </p>
  </div>
</template>

<style scoped>
.pane__head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.config {
  padding: 4px 0;
}

.hint {
  margin: 0 0 14px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.field--wide {
  grid-column: 1 / -1;
}

.field__error {
  color: var(--pay-color-danger);
  font-size: var(--text-label);
}

.blocked {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.gap {
  margin-top: 24px;
}
</style>
