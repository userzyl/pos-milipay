<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, formatMoney } from '@pos-web/shared'
import {
  PayAmount,
  PayDataTable,
  PayDetailPanel,
  PayQueryForm,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn,
  PayModal
} from '@pos-web/ui'
import { applyDmRefund, fetchDmTradeDetail, fetchDmTrades, type DmTrade } from '@/api/dm'
import { session } from '@/stores/instance'
import DmRefundForm from './DmRefundForm.vue'

/** P-DM-02 交易查询（dm.trade.read）；列表/详情/退款申请。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('dm.trade.read')
const canDetail = auth.can('dm.trade.detail')
const canRefund = auth.can('dm.refund.apply') && !readonly

const filters = reactive({ pay_no: '', out_trade_no: '', status: '' })
const {
  rows,
  status: listStatus,
  errorMessage,
  total,
  page,
  pageSize,
  load,
  search,
  reset,
  setPage
} = usePagedList<DmTrade>(fetchDmTrades)

const detail = ref<DmTrade | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showRefund = ref(false)
const saving = ref(false)

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 190 },
  { key: 'amount', title: '金额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'scene', title: '场景', dataIndex: 'scene', width: 110 },
  { key: 'created_at', title: '创建时间', dataIndex: 'created_at', width: 180 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 120 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '支付单号', value: value.pay_no },
    { label: '商户号', value: value.mch_no },
    { label: '金额', value: formatMoney({ amountFen: value.amount }) },
    { label: '手续费', value: formatMoney({ amountFen: value.fee }) },
    { label: '实收金额', value: formatMoney({ amountFen: value.paid_amount }) },
    { label: '状态', value: value.status },
    { label: '场景', value: value.scene || '—' },
    { label: '创建时间', value: formatDateTime(value.created_at) },
    { label: '支付时间', value: formatDateTime(value.paid_at) }
  ]
})

function queryParams() {
  return {
    pay_no: filters.pay_no || undefined,
    out_trade_no: filters.out_trade_no || undefined,
    status: filters.status || undefined
  }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.pay_no = ''
  filters.out_trade_no = ''
  filters.status = ''
  void reset()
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
    detail.value = await fetchDmTradeDetail(String(row['pay_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function submitRefund(payload: {
  pay_no: string
  out_refund_no: string
  amount: number
  reason_code?: string
}): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await applyDmRefund(payload, createIdempotencyKey())
    showRefund.value = false
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">交易查询</h1>
        <p class="page__hint">只看本直连商户交易；不显示服务商层级与成本。</p>
      </div>
      <button
        v-if="canRefund"
        type="button"
        class="primary-button"
        @click="showRefund = !showRefund"
      >
        {{ showRefund ? '收起退款' : '发起退款' }}
      </button>
    </header>

    <PayModal
      :open="showRefund"
      title="发起退款"
      width="md"
      @close="showRefund = false"
    >
      <DmRefundForm
        :saving="saving"
        @submit="submitRefund"
        @cancel="showRefund = false"
      />
    </PayModal>

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field"><span>支付单号</span><input v-model="filters.pay_no" /></label>
      <label class="field"><span>外部单号</span><input v-model="filters.out_trade_no" /></label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="INIT">已创建</option>
          <option value="PAYING">支付中</option>
          <option value="SUCCESS">支付成功</option>
          <option value="FAILED">支付失败</option>
          <option value="CLOSED">已关闭</option>
          <option value="PARTIAL_REFUNDED">部分退款</option>
          <option value="REFUNDED">已退款</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="交易详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="rows"
      row-key="pay_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      :empty-text="filters.pay_no ? '未查到该支付单' : '今日暂无交易'"
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'amount'" :amount-fen="Number(record.amount ?? 0)" />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="payment"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'created_at'">
          {{ formatDateTime(String(record.created_at ?? '')) }}
        </span>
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
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.primary-button {
  padding: 6px 16px;
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.field input,
.field select {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
