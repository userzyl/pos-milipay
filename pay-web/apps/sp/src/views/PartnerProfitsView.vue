<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { formatDateTime, formatMoney } from '@pos-web/shared'
import {
  PayAmount,
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn
} from '@pos-web/ui'
import { fetchPartnerProfitDetail, fetchPartnerProfits, type PartnerProfit } from '@/api/partner'
import { session } from '@/stores/instance'

/** P-SP-06 分润账单（sp.profit.read）；只读本服务商分润。 */
const auth = session().auth
const canPage = auth.can('sp.profit.read')
const canDetail = auth.can('sp.profit.detail')

const { rows, status: listStatus, errorMessage, load } = useList<PartnerProfit>(fetchPartnerProfits)
const detail = ref<PartnerProfit | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'profit_no', title: '分润单号', dataIndex: 'profit_no', width: 170 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 100 },
  { key: 'sp_no', title: '服务商', dataIndex: 'sp_no', width: 120 },
  { key: 'base_amount', title: '基数', dataIndex: 'base_amount', width: 120, align: 'right' },
  { key: 'rate_bp', title: '费率(bp)', dataIndex: 'rate_bp', width: 90, align: 'right' },
  { key: 'amount', title: '分润额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '分润单号', value: value.profit_no },
    { label: '账期', value: value.period },
    { label: '服务商', value: value.sp_no },
    { label: '代理层级', value: String(value.agent_level) },
    { label: '分润基数', value: formatMoney({ amountFen: value.base_amount }) },
    { label: '费率(bp)', value: String(value.rate_bp) },
    { label: '分润额', value: formatMoney({ amountFen: value.amount }) },
    { label: '规则版本', value: value.rule_version || '—' },
    { label: '状态', value: value.status },
    { label: '确认时间', value: formatDateTime(value.confirmed_at) }
  ]
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchPartnerProfitDetail(String(row['profit_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">分润账单</h1>
      <p class="page__hint">本服务商分润单只读查询，按账期与状态筛选。</p>
    </header>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="分润单详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="profit_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无分润单"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount
          v-if="column.key === 'base_amount' || column.key === 'amount'"
          :amount-fen="Number(record[column.key] ?? 0)"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="profit"
          :code="String(record.status ?? '')"
        />
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
