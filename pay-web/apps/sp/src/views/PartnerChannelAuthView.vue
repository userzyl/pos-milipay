<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import { fetchPartnerChannelAuth, type PartnerChannelAuthRow } from '@/api/partner-ext'

/**
 * P-SP-16 渠道授权状态与待重授权提醒（§4.13.3 / §18.1）。
 * 只返回本服务商名下商户的报备/授权台账；令牌、证书、私钥不在响应里。
 */
const auth = session().auth
const canRead = auth.can('sp.channelauth.read')
const rows = ref<PartnerChannelAuthRow[]>([])
const loading = ref(false)
const error = ref('')

function pending(row: PartnerChannelAuthRow): boolean {
  return !['ACTIVE', 'OPENED', '已开通'].includes(row.reportStatus)
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    rows.value = await fetchPartnerChannelAuth()
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">渠道授权状态</h1>
      <p class="page__hint">
        报备/授权未获回执即视为「未开通」，该商户不能下单；令牌失效会阻断该商户新交易并提示重授权（§4.13.3）。
      </p>
    </header>

    <PayPageState v-if="!canRead" state="forbidden" description="当前账号没有查看渠道授权状态的权限。" />
    <PayPageState v-else-if="loading" state="loading" />
    <PayPageState v-else-if="error" state="error" :description="error" @retry="load" />
    <PayPageState v-else-if="rows.length === 0" state="empty" description="名下商户暂未建立渠道报备/授权台账。" />

    <table v-else class="table">
      <thead>
        <tr><th>商户号</th><th>渠道</th><th>号源</th><th>渠道商户号</th><th>报备/授权状态</th><th>到期时间</th><th>提醒</th></tr>
      </thead>
      <tbody>
        <tr v-for="(row, index) in rows" :key="`${row.sourceNo}-${row.channelCode}-${index}`">
          <td>{{ row.mchNo }}</td>
          <td>{{ row.channelCode }}</td>
          <td>{{ row.sourceNo }}</td>
          <td class="mono">{{ row.channelMerchantId ?? '—' }}</td>
          <td>{{ row.reportStatus }}</td>
          <td>{{ row.expireAt ?? '—' }}</td>
          <td><strong v-if="pending(row)" class="warn">待重授权 / 未开通</strong><span v-else>正常</span></td>
        </tr>
      </tbody>
    </table>
  </section>
</template>

<style scoped>
.table { width: 100%; border-collapse: collapse; font-size: var(--text-body); }
.table th, .table td { padding: 8px 10px; text-align: left; border-bottom: 1px solid var(--border); }
.table th { color: var(--ink-3); font-weight: 500; }
.mono { font-family: var(--font-mono); }
.warn { color: var(--warn); }
</style>
