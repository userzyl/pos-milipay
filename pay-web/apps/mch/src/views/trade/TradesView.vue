<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { formatDateTime, formatMoney } from '@pos-web/shared'
import {
  PayAmount,
  PayDataTable,
  PayDetailPanel,
  PayQueryForm,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn
} from '@pos-web/ui'
import { fetchMerchantOrderDetail, fetchMerchantOrders, type MerchantOrderView } from '@/api/trade'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'

/**
 * P-MC-02 商户交易查询（mch.trade.read）。
 *
 * 只读列表 + 详情；退款入口由 P-MC-03 承接，导出走商户端导出任务链（mch.trade.export）。
 */
const auth = session().auth
const canPage = auth.can('mch.trade.read')
const canDetail = auth.can('mch.trade.detail')

const filters = reactive({
  pay_no: '',
  out_trade_no: '',
  status: '',
  statuses: '',
  channel_codes: '',
  scene: '',
  amount_min: '',
  amount_max: '',
  no_suffix: '',
  time_field: 'TRADE' as 'TRADE' | 'COMPLETE',
  from: '',
  to: ''
})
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
} = usePagedList<MerchantOrderView>(fetchMerchantOrders)

const detail = ref<MerchantOrderView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 190 },
  { key: 'amount', title: '金额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'scene', title: '场景', dataIndex: 'scene', width: 110 },
  { key: 'created_at', title: '创建时间', dataIndex: 'created_at', width: 180 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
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
    status: filters.status || undefined,
    statuses: filters.statuses || undefined,
    channel_codes: filters.channel_codes || undefined,
    scene: filters.scene || undefined,
    amount_min: filters.amount_min ? Number(filters.amount_min) : undefined,
    amount_max: filters.amount_max ? Number(filters.amount_max) : undefined,
    no_suffix: filters.no_suffix || undefined,
    time_field: filters.time_field,
    from: filters.from || undefined,
    to: filters.to || undefined
  }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.pay_no = ''
  filters.out_trade_no = ''
  filters.status = ''
  filters.statuses = ''
  filters.channel_codes = ''
  filters.scene = ''
  filters.amount_min = ''
  filters.amount_max = ''
  filters.no_suffix = ''
  filters.time_field = 'TRADE'
  filters.from = ''
  filters.to = ''
  void reset()
}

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
    detail.value = await fetchMerchantOrderDetail(String(row['pay_no'] ?? ''))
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
      <div>
        <h1 class="page__title">交易查询</h1>
        <p class="page__hint">本商户交易的只读查询，按支付单号与状态筛选。</p>
      </div>
      <ExportButton
        path="/v1/mch/trades/export"
        permission="mch.trade.export"
        export-type="商户交易"
        label="导出交易"
        :query="{
          pay_no: filters.pay_no || undefined,
          out_trade_no: filters.out_trade_no || undefined,
          status: filters.status || undefined
        }"
      />
    </header>

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>支付单号</span>
        <input v-model="filters.pay_no" placeholder="pay_no" />
      </label>
      <label class="field">
        <span>外部单号</span>
        <input v-model="filters.out_trade_no" placeholder="out_trade_no" />
      </label>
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
          <option value="UNKNOWN">未知态</option>
        </select>
      </label>
      <label class="field">
        <span>状态多选</span>
        <input v-model="filters.statuses" placeholder="SUCCESS,UNKNOWN" />
      </label>
      <label class="field">
        <span>渠道多选</span>
        <input v-model="filters.channel_codes" placeholder="WXPAY,ALIPAY" />
      </label>
      <label class="field">
        <span>场景</span>
        <input v-model="filters.scene" />
      </label>
      <label class="field">
        <span>金额下限（分）</span>
        <input v-model="filters.amount_min" inputmode="numeric" />
      </label>
      <label class="field">
        <span>金额上限（分，不含）</span>
        <input v-model="filters.amount_max" inputmode="numeric" />
      </label>
      <label class="field">
        <span>单号后 6 位</span>
        <input v-model="filters.no_suffix" />
      </label>
      <label class="field">
        <span>时间口径</span>
        <select v-model="filters.time_field">
          <option value="TRADE">交易时间</option>
          <option value="COMPLETE">完成时间</option>
        </select>
      </label>
      <label class="field">
        <span>开始时间</span>
        <input v-model="filters.from" type="datetime-local" />
      </label>
      <label class="field">
        <span>结束时间</span>
        <input v-model="filters.to" type="datetime-local" />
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
        <span v-else>{{ cellValue(record, column.key) }}</span>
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
  gap: 16px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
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
