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
import {
  downloadMerchantSettlementCsv,
  fetchMerchantSettlementDetail,
  fetchMerchantSettlements,
  type MerchantSettleOrder
} from '@/api/settle'
import { saveBlob } from '@/api/download'
import { session } from '@/stores/instance'

/** P-MC-04 商户结算记录（mch.settlement.read）；只读列表、详情，以及按权限下载对账单。 */
const auth = session().auth
const canPage = auth.can('mch.settlement.read')
const canDetail = auth.can('mch.settlement.detail')
const canDownload = auth.can('mch.settlement.download')

const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<MerchantSettleOrder>(fetchMerchantSettlements)
const detail = ref<MerchantSettleOrder | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const downloading = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'settle_no', title: '结算单号', dataIndex: 'settle_no', width: 190 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 120 },
  { key: 'gross', title: '交易总额', dataIndex: 'gross', width: 130, align: 'right' },
  { key: 'net', title: '净额', dataIndex: 'net', width: 130, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '结算单号', value: value.settle_no },
    { label: '账期', value: value.period },
    { label: '交易总额', value: formatMoney({ amountFen: value.gross }) },
    { label: '手续费', value: formatMoney({ amountFen: value.fee }) },
    { label: '退款', value: formatMoney({ amountFen: value.refund_amt }) },
    { label: '调整', value: formatMoney({ amountFen: value.adjust_amt }) },
    { label: '净额', value: formatMoney({ amountFen: value.net }) },
    { label: '状态', value: value.status },
    { label: '结算时间', value: formatDateTime(value.paid_at) }
  ]
})

function cellValue(record: Record<string, unknown>, key: unknown): string {
  const value = record[String(key ?? '')]
  return value === null || value === undefined || value === '' ? '—' : String(value)
}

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
    detail.value = await fetchMerchantSettlementDetail(String(row['settle_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function download(row: Record<string, unknown>): Promise<void> {
  const settleNo = String(row['settle_no'] ?? '')
  actionError.value = ''
  downloading.value = settleNo
  try {
    saveBlob(await downloadMerchantSettlementCsv(settleNo), `settle-${settleNo}.csv`)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    downloading.value = ''
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">结算记录</h1>
      <p class="page__hint">本商户结算单与明细查询；账期可下载时会显示下载入口。</p>
    </header>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="结算单详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="settle_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无结算记录"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'gross'" :amount-fen="Number(record.gross ?? 0)" />
        <PayAmount v-else-if="column.key === 'net'" :amount-fen="Number(record.net ?? 0)" />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="settlement"
          :code="String(record.status ?? '')"
        />
        <span v-else>{{ cellValue(record, column.key) }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button
          v-if="canDownload"
          type="button"
          class="link-button"
          :disabled="downloading === String(record.settle_no)"
          @click="download(record)"
        >
          下载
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
