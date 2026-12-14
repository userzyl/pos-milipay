<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { formatDate } from '@pos-web/shared'
import { PayDataTable, PayPageState, PayStatusTag, PayDetailPanel, type PayDetailItem, type PayTableColumn } from '@pos-web/ui'
import { fetchDmSettleConfig, type DmSettleConfig } from '@/api/dm'
import { session } from '@/stores/instance'

/**
 * P-DM-07 门店与独立结算配置（需求 §7）。
 *
 * 直连的结算差异：**独立结算、渠道直连**，平台不代其对账。
 * 因此每店是否"独立结算"是核心信息，也是合单的前置条件之一。
 */
const auth = session().auth
const canRead = auth.can('dm.settlement.read')

const config = ref<DmSettleConfig | null>(null)
const loading = ref(false)
const error = ref('')

const columns: readonly PayTableColumn[] = [
  { key: 'store_name', title: '门店', dataIndex: 'store_name', width: 180 },
  { key: 'store_no', title: '门店编号', dataIndex: 'store_no', width: 140 },
  { key: 'settle_mode', title: '结算方式', dataIndex: 'settle_mode', width: 110 },
  { key: 'independent', title: '独立结算', dataIndex: 'independent', width: 110 },
  { key: 'account_mask', title: '结算账户', dataIndex: 'account_mask', width: 200 }
]

const state = computed(() => {
  if (!canRead) return 'forbidden' as const
  if (loading.value) return 'loading' as const
  if (error.value) return 'error' as const
  return config.value ? ('ready' as const) : ('empty' as const)
})

const baseItems = computed<readonly PayDetailItem[]>(() => {
  const value = config.value
  if (!value) return []
  return [
    { label: '结算方式', value: value.settle_mode },
    { label: '结算账户名', value: value.settle_account_name },
    { label: '结算账号', value: value.settle_account_mask },
    { label: '开户行', value: value.bank_name },
    { label: '账户验真', value: value.verified ? `已验证（${formatDate(value.verified_at)}）` : '未验证' }
  ]
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    config.value = await fetchDmSettleConfig()
  } catch (caught) {
    error.value = errorOf(caught)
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
      <h1 class="page__title">门店与独立结算</h1>
      <p class="page__hint">
        直连商户独立结算、渠道直连，平台不代其对账。独立结算配置是合单能力的四项前置之一；未配置时无法开启合单。
      </p>
    </header>

    <PayPageState v-if="!canRead" state="forbidden" description="当前账号没有查看结算配置的权限，所以这里不显示任何结算信息。这不是没有配置，请联系直连管理员开通权限。" />
    <PayPageState v-else-if="state === 'loading'" state="loading" />
    <PayPageState v-else-if="state === 'error'" state="error" :description="error" @retry="load" />
    <PayPageState v-else-if="state === 'empty'" state="empty" :description="'还没有结算配置。直连商户建档后需绑定对公结算账户并完成验真，才能出结算单。'" />

    <template v-else-if="config">
      <section class="block">
        <h2 class="block__title">结算账户</h2>
        <div class="verify" :class="config.verified ? 'is-ok' : 'is-warn'">
          <PayStatusTag :code="config.verified ? 'SUCCESS' : 'PENDING'" kind="account" />
          <span>{{ config.verified ? '账户已验真，可正常出结算单' : '账户未验真，结算将被阻断' }}</span>
        </div>
        <PayDetailPanel title="结算账户信息" :items="baseItems" />
      </section>

      <section class="block">
        <h2 class="block__title">门店结算配置</h2>
        <PayDataTable
          :columns="columns"
          :rows="config.stores"
          row-key="store_no"
          :total="config.stores.length"
          empty-text="还没有门店。请先在门店管理中新增门店，再回来配置独立结算。"
        >
          <template #bodyCell="{ column, text }">
            <template v-if="column.key === 'independent'">
              <span :class="text ? 'ok' : 'off'">{{ text ? '独立结算' : '随主体结算' }}</span>
            </template>
            <template v-else-if="column.key === 'account_mask'">
              <span class="mono">{{ text }}</span>
            </template>
            <template v-else>{{ text }}</template>
          </template>
        </PayDataTable>
      </section>
    </template>
  </section>
</template>

<style scoped>
.page__header { margin-bottom: 14px; }
.page__title { margin: 0 0 4px; color: var(--ink-1); font-weight: 650; font-size: var(--text-title); }
.page__hint { max-width: 76ch; margin: 0; color: var(--ink-3); font-size: var(--text-body); line-height: 1.7; }
.block { margin-bottom: 18px; }
.block__title { margin: 0 0 10px; color: var(--ink-1); font-weight: 600; font-size: var(--text-section); }
.verify { display: flex; gap: 10px; align-items: center; padding: 10px 12px; margin-bottom: 12px; font-size: var(--text-body); border-radius: var(--radius-sm); }
.verify.is-ok { color: var(--up); background: var(--up-soft); border: 1px solid var(--up-border); }
.verify.is-warn { color: var(--warn); background: var(--warn-soft); border: 1px solid var(--warn-border); }
.ok { color: var(--up); }
.off { color: var(--ink-3); }
.mono { font-family: var(--font-mono); }
</style>
