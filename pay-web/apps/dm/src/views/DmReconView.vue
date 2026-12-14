<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { PayDataTable, PayPageState, PayStatStrip, PayStatusTag, type PayStatItem, type PayTableColumn } from '@pos-web/ui'
import { fetchDmReconBatches, type DmReconBatch } from '@/api/dm'
import { session } from '@/stores/instance'

/**
 * P-DM-09 对账与差异（需求 §18.1）。
 *
 * 直连独立对账：与服务商完全不可见，也不进平台的间连对账批次。
 * 「已对平」与「有差异」必须一眼分开——差异不进结算。
 */
const auth = session().auth
const canRead = auth.can('dm.settlement.read')

const rows = ref<readonly DmReconBatch[]>([])
const loading = ref(false)
const error = ref('')

const columns: readonly PayTableColumn[] = [
  { key: 'batch_no', title: '批次号', dataIndex: 'batch_no', width: 190 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 120 },
  { key: 'matched_amount_display', title: '对平金额', dataIndex: 'matched_amount_display', width: 150, align: 'right' },
  { key: 'diff_count', title: '差异笔数', dataIndex: 'diff_count', width: 110, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 140 }
]

const state = computed(() => {
  if (!canRead) return 'forbidden' as const
  if (loading.value) return 'loading' as const
  if (error.value) return 'error' as const
  return rows.value.length === 0 ? ('empty' as const) : ('ready' as const)
})

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const matched = all.filter((row) => row.status === 'MATCHED').length
  const pending = all.filter((row) => row.diff_count > 0).length
  return [
    { label: '对账批次', value: String(all.length), unit: '个' },
    { label: '已对平', value: String(matched), unit: '个', tone: 'up' },
    {
      label: '有差异',
      value: String(pending),
      unit: '个',
      tone: pending > 0 ? ('warn' as const) : ('neutral' as const),
      hint: '有差异的批次不进结算'
    }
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
    rows.value = await fetchDmReconBatches()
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
      <h1 class="page__title">对账与差异</h1>
      <p class="page__hint">
        直连独立对账，与服务商完全不可见，也不进平台的间连对账批次。有差异的批次不进结算，差异处置完才出结算单。
      </p>
    </header>

    <PayStatStrip v-if="canRead" :items="stats" label="对账概览" />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="batch_no"
      :total="rows.length"
      :state="state"
      :error-text="error"
      empty-text="还没有对账批次。渠道通常在次日凌晨下发账单，生成批次后会自动出现在这里；若长时间为空，请检查渠道授权是否有效。"
      @retry="load"
    >
      <template #bodyCell="{ column, text }">
        <template v-if="column.key === 'status'">
          <PayStatusTag :code="String(text)" kind="recon" />
        </template>
        <template v-else-if="column.key === 'diff_count'">
          <span :class="Number(text) > 0 ? 'has-diff' : 'no-diff'">{{ text }}</span>
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有查看对账的权限，所以这里不显示任何批次。这不是没有批次，请联系直连管理员开通「对账查看」权限。"
    />
  </section>
</template>

<style scoped>
.page__header { margin-bottom: 14px; }
.page__title { margin: 0 0 4px; color: var(--ink-1); font-weight: 650; font-size: var(--text-title); }
.page__hint { max-width: 76ch; margin: 0; color: var(--ink-3); font-size: var(--text-body); line-height: 1.7; }
.has-diff { color: var(--warn); font-weight: 600; font-variant-numeric: tabular-nums; }
.no-diff { color: var(--ink-3); font-variant-numeric: tabular-nums; }
</style>
