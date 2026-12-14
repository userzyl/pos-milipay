<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, formatMoney } from '@pos-web/shared'
import {
  PayAmount,
  PayDataTable,
  PayDetailPanel,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  closeAbnormalOrder,
  closeAdminOrder,
  fetchAbnormalOrders,
  fetchAdminOrderDetail,
  fetchAdminOrderRecordsDetail,
  fetchAdminOrders,
  fetchAdminRefunds,
  retryAdminRefund,
  type AbnormalOrderView,
  type AdminOrderDetailView,
  type AdminOrderView,
  type AdminRefundView
} from '@/api/trade'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'

/**
 * P-OP-06 平台交易流水（trade.order.page）+ 异常单池（trade.abnormal.read）。
 *
 * 详情/关单需要 tenant_id；列表行不返回 tenant_id，因此只有在筛选区填写租户 ID 后开放。
 * 异常单仅 RESOLVED 可显式关闭（04 §6.3），关闭需 trade.abnormal.write 且为写态。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('trade.order.page')
const canDetail = auth.can('trade.order.detail')
const canClose = auth.can('trade.order.close')
const canAbnormalRead = auth.can('trade.abnormal.read')
const canAbnormalClose = auth.can('trade.abnormal.write')
const canRefundRetry = auth.can('trade.refund.write') && !readonly

const filters = reactive({
  tenant_id: '',
  pay_no: '',
  out_trade_no: '',
  mch_no: '',
  status: '',
  sp_no: '',
  app_id: '',
  channel_codes: '',
  source_no: '',
  scene: '',
  statuses: '',
  amount_min: '',
  amount_max: '',
  channel_order_no: '',
  refund_no: '',
  no_suffix: '',
  payer_tail: '',
  time_field: 'TRADE' as 'TRADE' | 'COMPLETE',
  from: '',
  to: '',
  order_by: 'TRADE_TIME' as 'TRADE_TIME' | 'AMOUNT' | 'STATUS',
  has_refund: false,
  has_split: false,
  has_dispute: false,
  abnormal_pool: false,
  retry_over: ''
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
} = usePagedList<AdminOrderView>(fetchAdminOrders)

const abnormalFilters = reactive({ pool_type: '', status: '' })
const {
  rows: abnormalRows,
  status: abnormalStatus,
  errorMessage: abnormalError,
  total: abnormalTotal,
  page: abnormalPage,
  pageSize: abnormalPageSize,
  load: loadAbnormal,
  search: searchAbnormal,
  reset: resetAbnormal,
  setPage: setAbnormalPage
} = usePagedList<AbnormalOrderView>(fetchAbnormalOrders)

/** §9.9.8#3：平台退款记录（原只有商户侧入口）。测试桩可能未提供该导出，降级为空列表。 */
const refundFilters = reactive({ status: '', pay_no: '', refund_no: '' })
function loadAdminRefunds(query: Record<string, unknown>) {
  if (typeof fetchAdminRefunds !== 'function') {
    return Promise.resolve({ list: [], total: 0, has_more: false })
  }
  return fetchAdminRefunds({ ...query, tenant_id: filters.tenant_id || undefined })
}
const {
  rows: refundRows,
  status: refundStatus,
  errorMessage: refundError,
  total: refundTotal,
  page: refundPage,
  pageSize: refundPageSize,
  load: loadRefundList,
  search: searchRefundList,
  setPage: setRefundPage
} = usePagedList<AdminRefundView>(loadAdminRefunds)

const detail = ref<AdminOrderView | null>(null)
const detailFull = ref<AdminOrderDetailView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

/** 平台账号跨租户查询必须显式给 tenant_id；缺租户时是"还没选"，不是"加载失败"。 */
const tenantRequired = computed(
  () => listStatus.value === 'error' && errorMessage.value.includes('租户')
)
const tableState = computed(() => {
  if (!canPage) return 'forbidden'
  if (tenantRequired.value) return 'ready'
  return listStatus.value
})
const emptyText = computed(() => {
  if (tenantRequired.value) return '跨租户查询需先填写租户 ID，再点查询'
  return filters.pay_no ? '未查到该支付单' : '今日暂无交易'
})
const detailEnabled = computed(() => canDetail && Boolean(filters.tenant_id))
const closeEnabled = computed(() => canClose && !readonly)
const abnormalTableState = computed(() => (canAbnormalRead ? abnormalStatus.value : 'forbidden'))
const abnormalCloseEnabled = computed(() => canAbnormalClose && !readonly)

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const succeeded = all.filter(
    (row) => row.status === 'SUCCESS' || row.status === 'PARTIAL_REFUNDED' || row.status === 'REFUNDED'
  ).length
  const items: PayStatItem[] = [
    {
      label: '匹配交易',
      value: String(total.value),
      unit: '笔',
      hint: '按当前筛选条件由服务端统计'
    },
    {
      label: '本页成功',
      value: String(succeeded),
      unit: '笔',
      tone: succeeded > 0 ? ('up' as const) : ('neutral' as const)
    }
  ]
  if (canDetail) {
    items.push({ label: '退款记录', value: String(refundTotal.value), unit: '笔', hint: '填写租户 ID 后可查' })
  }
  if (canAbnormalRead) {
    items.push({
      label: '异常单',
      value: String(abnormalTotal.value),
      unit: '笔',
      tone: abnormalTotal.value > 0 ? ('warn' as const) : ('neutral' as const)
    })
  }
  return items
})

const columns: readonly PayTableColumn[] = [
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 190 },
  { key: 'out_trade_no', title: '商户单号', dataIndex: 'out_trade_no', width: 170 },
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 140 },
  { key: 'amount', title: '金额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'fee', title: '手续费', dataIndex: 'fee', width: 100, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'channel_code', title: '渠道/号源', dataIndex: 'channel_code', width: 140 },
  { key: 'attempt_no', title: '尝试', dataIndex: 'attempt_no', width: 80, align: 'right' },
  { key: 'created_at', title: '交易时间', dataIndex: 'created_at', width: 180 },
  { key: 'paid_at', title: '完成时间', dataIndex: 'paid_at', width: 180 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

const refundColumns: readonly PayTableColumn[] = [
  { key: 'refund_no', title: '退款单号', dataIndex: 'refund_no', width: 190 },
  { key: 'out_refund_no', title: '外部退款单号', dataIndex: 'out_refund_no', width: 170 },
  { key: 'pay_no', title: '原支付单', dataIndex: 'pay_no', width: 190 },
  { key: 'amount', title: '退款金额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'refundable_before', title: '原单可退', dataIndex: 'refundable_before', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 110 }
]

async function retryRefund(row: Record<string, unknown>): Promise<void> {
  if (!filters.tenant_id) {
    actionError.value = '重试退款需要先在筛选中填写租户 ID'
    return
  }
  actionError.value = ''
  try {
    await retryAdminRefund(filters.tenant_id, String(row['refund_no'] ?? ''),
      createIdempotencyKey())
    await loadRefundList()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

const abnormalColumns: readonly PayTableColumn[] = [
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 190 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
  { key: 'pool_type', title: '池类型', dataIndex: 'pool_type', width: 100 },
  { key: 'query_count', title: '查询次数', dataIndex: 'query_count', width: 90, align: 'right' },
  { key: 'deadline_at', title: '截止时间', dataIndex: 'deadline_at', width: 180 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 130 }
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
    { label: '状态', value: value.status_display || value.status },
    { label: '渠道', value: value.channel_code || '—' },
    { label: '号源', value: value.source_no || '—' },
    { label: '商户单号', value: value.out_trade_no || '—' },
    { label: '尝试次数', value: `${value.attempt_no ?? 1}/${value.attempt_count ?? 1}` },
    { label: '创建时间', value: formatDateTime(value.created_at) },
    { label: '支付时间', value: formatDateTime(value.paid_at) }
  ]
})

function queryParams() {
  return {
    tenant_id: filters.tenant_id || undefined,
    sp_no: filters.sp_no || undefined,
    mch_no: filters.mch_no || undefined,
    app_id: filters.app_id || undefined,
    channel_codes: filters.channel_codes || undefined,
    source_no: filters.source_no || undefined,
    scene: filters.scene || undefined,
    statuses: filters.statuses || filters.status || undefined,
    amount_min: filters.amount_min ? Number(filters.amount_min) : undefined,
    amount_max: filters.amount_max ? Number(filters.amount_max) : undefined,
    pay_no: filters.pay_no || undefined,
    out_trade_no: filters.out_trade_no || undefined,
    channel_order_no: filters.channel_order_no || undefined,
    refund_no: filters.refund_no || undefined,
    no_suffix: filters.no_suffix || undefined,
    payer_tail: filters.payer_tail || undefined,
    has_refund: filters.has_refund || undefined,
    has_split: filters.has_split || undefined,
    has_dispute: filters.has_dispute || undefined,
    abnormal_pool: filters.abnormal_pool || undefined,
    retry_over: filters.retry_over ? Number(filters.retry_over) : undefined,
    time_field: filters.time_field,
    from: filters.from || undefined,
    to: filters.to || undefined,
    order_by: filters.order_by
  }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.tenant_id = ''
  filters.pay_no = ''
  filters.out_trade_no = ''
  filters.mch_no = ''
  filters.status = ''
  filters.sp_no = ''
  filters.app_id = ''
  filters.channel_codes = ''
  filters.source_no = ''
  filters.scene = ''
  filters.statuses = ''
  filters.amount_min = ''
  filters.amount_max = ''
  filters.channel_order_no = ''
  filters.refund_no = ''
  filters.no_suffix = ''
  filters.payer_tail = ''
  filters.time_field = 'TRADE'
  filters.from = ''
  filters.to = ''
  filters.order_by = 'TRADE_TIME'
  filters.has_refund = false
  filters.has_split = false
  filters.has_dispute = false
  filters.abnormal_pool = false
  filters.retry_over = ''
  detailFull.value = null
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
  if (!filters.tenant_id) {
    actionError.value = '查看详情需要先在筛选中填写租户 ID'
    return
  }
  detailLoading.value = true
  actionError.value = ''
  const payNo = String(row['pay_no'] ?? '')
  try {
    detail.value = await fetchAdminOrderDetail(filters.tenant_id, payNo)
    // §9.9.5：时间线/回调/异常池/归属快照一屏可见；失败不影响基础详情展示。
    try {
      detailFull.value = await fetchAdminOrderRecordsDetail(filters.tenant_id, payNo)
    } catch {
      detailFull.value = null
    }
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function closeRow(row: Record<string, unknown>): Promise<void> {
  if (!filters.tenant_id) {
    actionError.value = '关单需要先在筛选中填写租户 ID'
    return
  }
  const payNo = String(row['pay_no'] ?? '')
  if (!window.confirm(`确认关闭支付单 ${payNo}？`)) return
  actionError.value = ''
  try {
    await closeAdminOrder({ tenant_id: filters.tenant_id, pay_no: payNo }, createIdempotencyKey())
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

function onAbnormalSearch(): void {
  void searchAbnormal({
    pool_type: abnormalFilters.pool_type || undefined,
    status: abnormalFilters.status || undefined
  })
}

function onAbnormalReset(): void {
  abnormalFilters.pool_type = ''
  abnormalFilters.status = ''
  void resetAbnormal()
}

async function closeAbnormalRow(row: Record<string, unknown>): Promise<void> {
  const payNo = String(row['pay_no'] ?? '')
  const tenantId = String(row['tenant_id'] ?? '')
  const poolType = String(row['pool_type'] ?? '')
  if (String(row['status'] ?? '') !== 'RESOLVED') {
    actionError.value = '仅 RESOLVED 状态的异常单可关闭，HANDLING 需先转 RESOLVED'
    return
  }
  const resolutionInput = window.prompt(`异常单 ${payNo} 的处理结论（必填）`)
  if (resolutionInput === null) return
  const resolution = resolutionInput.trim()
  if (!resolution) {
    actionError.value = '处理结论不能为空'
    return
  }
  const reasonInput = window.prompt(`异常单 ${payNo} 的原因码（可选）`)
  if (reasonInput === null) return
  actionError.value = ''
  try {
    await closeAbnormalOrder(
      {
        tenant_id: tenantId,
        pay_no: payNo,
        pool_type: poolType,
        resolution,
        ...(reasonInput.trim() ? { reason_code: reasonInput.trim() } : {})
      },
      createIdempotencyKey()
    )
    await loadAbnormal()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

onMounted(() => {
  void load()
  if (canAbnormalRead) void loadAbnormal()
  if (canDetail && filters.tenant_id) void loadRefundList()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">交易流水</h1>
        <p class="page__hint">
          平台账号跨租户查询需填写租户 ID；详情与关单同样依赖它。可按支付单号、商户号、状态查询。
        </p>
      </div>
      <ExportButton
        path="/v1/admin/trade/orders/export"
        permission="trade.order.export"
        export-type="交易流水"
        label="导出交易流水"
      />
    </header>

    <PayStatStrip :items="stats" label="交易概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="详情/关单必填" />
      </label>
      <label class="field">
        <span>支付单号</span>
        <input v-model="filters.pay_no" placeholder="pay_no" />
      </label>
      <label class="field">
        <span>商户号</span>
        <input v-model="filters.mch_no" placeholder="mch_no" />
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
        <span>服务商</span>
        <input v-model="filters.sp_no" placeholder="sp_no（平台按服务商批量查）" />
      </label>
      <label class="field">
        <span>应用</span>
        <input v-model="filters.app_id" placeholder="app_id" />
      </label>
      <label class="field">
        <span>渠道多选</span>
        <input v-model="filters.channel_codes" placeholder="WXPAY,ALIPAY" />
      </label>
      <label class="field">
        <span>号源（仅平台）</span>
        <input v-model="filters.source_no" placeholder="source_no" />
      </label>
      <label class="field">
        <span>场景</span>
        <input v-model="filters.scene" placeholder="NATIVE/JSAPI/..." />
      </label>
      <label class="field">
        <span>状态多选</span>
        <input v-model="filters.statuses" placeholder="SUCCESS,UNKNOWN" />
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
        <span>渠道单号</span>
        <input v-model="filters.channel_order_no" />
      </label>
      <label class="field">
        <span>退款单号</span>
        <input v-model="filters.refund_no" />
      </label>
      <label class="field">
        <span>单号后 6 位</span>
        <input v-model="filters.no_suffix" />
      </label>
      <label class="field">
        <span>付款人后四位</span>
        <input v-model="filters.payer_tail" />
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
      <label class="field">
        <span>排序</span>
        <select v-model="filters.order_by">
          <option value="TRADE_TIME">交易时间</option>
          <option value="AMOUNT">金额</option>
          <option value="STATUS">状态</option>
        </select>
      </label>
      <label class="field field--check">
        <span>有退款</span>
        <input v-model="filters.has_refund" type="checkbox" />
      </label>
      <label class="field field--check">
        <span>有分账</span>
        <input v-model="filters.has_split" type="checkbox" />
      </label>
      <label class="field field--check">
        <span>有争议</span>
        <input v-model="filters.has_dispute" type="checkbox" />
      </label>
      <label class="field field--check">
        <span>异常池</span>
        <input v-model="filters.abnormal_pool" type="checkbox" />
      </label>
      <label class="field">
        <span>重试 &gt; N</span>
        <input v-model="filters.retry_over" inputmode="numeric" />
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="交易详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null; detailFull = null"
    />

    <section v-if="detailFull" class="timeline">
      <h2 class="timeline__title">状态迁移时间线与处置记录</h2>
      <ol class="timeline__list">
        <li v-for="trace in detailFull.traces" :key="`${trace.occurred_at}-${trace.to_status}`">
          <span class="timeline__time">{{ formatDateTime(trace.occurred_at) }}</span>
          <span>{{ trace.from_status || '—' }} → {{ trace.to_status }}</span>
          <span class="timeline__meta">来源 {{ trace.source }}{{ trace.reason_code ? ` / ${trace.reason_code}` : '' }}</span>
        </li>
      </ol>
      <p class="timeline__meta">
        归属快照：{{ detailFull.attribution?.biz_owner || '—' }} / 路由 {{ detailFull.attribution?.route_owner || '—' }}；
        回调 {{ detailFull.callbacks.length }} 条；异常池 {{ detailFull.abnormals.length }} 条。
      </p>
      <p class="timeline__meta">
        关联退款请用退款单号在「平台退款记录」下钻；关联分账/结算/对账按单号跳转对应管理页，保留租户与支付单筛选上下文。
      </p>
    </section>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="pay_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      :empty-text="emptyText"
      empty-art
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'amount'" :amount-fen="Number(record.amount ?? 0)" />
        <PayAmount
          v-else-if="column.key === 'fee'"
          :amount-fen="Number(record.fee ?? 0)"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="payment"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'created_at'">
          {{ formatDateTime(String(record.created_at ?? '')) }}
        </span>
        <span v-else-if="column.key === 'paid_at'">
          {{ formatDateTime(String(record.paid_at ?? '')) }}
        </span>
        <span v-else-if="column.key === 'attempt_no'">
          {{ record.attempt_no ?? 1 }}/{{ record.attempt_count ?? 1 }}
        </span>
        <span v-else>{{ cellValue(record, column.key) }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="detailEnabled" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button
          v-if="closeEnabled && filters.tenant_id && record.status !== 'SUCCESS'"
          type="button"
          class="link-button is-danger"
          @click="closeRow(record)"
        >
          关单
        </button>
      </template>
    </PayDataTable>

    <section v-if="canDetail" class="abnormal">
      <header class="abnormal__header">
        <h2 class="abnormal__title">平台退款记录</h2>
        <p class="abnormal__hint">
          退款不能结掉拒付；存在未结拒付/争议时后端会拒绝退款。填写租户 ID 后可按状态、支付单号、退款单号筛选。
        </p>
      </header>
      <PayQueryForm
        :loading="refundStatus === 'loading'"
        @search="() => searchRefundList({ ...refundFilters })"
        @reset="() => { refundFilters.status = ''; refundFilters.pay_no = ''; refundFilters.refund_no = ''; void loadRefundList() }"
      >
        <label class="field">
          <span>状态</span>
          <select v-model="refundFilters.status">
            <option value="">全部</option>
            <option value="APPLIED">已申请</option>
            <option value="APPROVING">审核中</option>
            <option value="PROCESSING">退款中</option>
            <option value="SUCCESS">成功</option>
            <option value="FAILED">失败</option>
          </select>
        </label>
        <label class="field">
          <span>支付单号</span>
          <input v-model="refundFilters.pay_no" />
        </label>
        <label class="field">
          <span>退款单号</span>
          <input v-model="refundFilters.refund_no" />
        </label>
      </PayQueryForm>
      <PayDataTable
        :columns="refundColumns"
        :rows="refundRows"
        row-key="refund_no"
        :state="refundStatus"
        :loading="refundStatus === 'loading'"
        :error-text="refundError"
        empty-text="填写租户 ID 后可查询平台退款记录"
        :total="refundTotal"
        :page="refundPage"
        :page-size="refundPageSize"
        @retry="loadRefundList"
        @page-change="setRefundPage"
      >
        <template #bodyCell="{ column, record }">
          <PayAmount
            v-if="column.key === 'amount' || column.key === 'refundable_before'"
            :amount-fen="Number(record[String(column.key)] ?? 0)"
          />
          <PayStatusTag
            v-else-if="column.key === 'status'"
            kind="refund"
            :code="String(record.status ?? '')"
          />
          <button
            v-else-if="column.key === 'actions' && canRefundRetry && record.status === 'FAILED'"
            type="button"
            class="link-button"
            @click="retryRefund(record)"
          >
            重试
          </button>
          <span v-else>{{ cellValue(record, column.key) }}</span>
        </template>
      </PayDataTable>
    </section>

    <section v-if="canAbnormalRead" class="abnormal">
      <header class="abnormal__header">
        <h2 class="abnormal__title">异常单池</h2>
        <p class="abnormal__hint">仅 RESOLVED 状态可显式关闭；24h 到期自动落 RESOLVED/IGNORED。</p>
      </header>

      <PayQueryForm
        :loading="abnormalStatus === 'loading'"
        @search="onAbnormalSearch"
        @reset="onAbnormalReset"
      >
        <label class="field">
          <span>池类型</span>
          <input v-model="abnormalFilters.pool_type" placeholder="pool_type" />
        </label>
        <label class="field">
          <span>状态</span>
          <select v-model="abnormalFilters.status">
            <option value="">全部</option>
            <option value="OPEN">待处理</option>
            <option value="RESOLVED">已出结论</option>
            <option value="CLOSED">已关闭</option>
          </select>
        </label>
      </PayQueryForm>

      <PayDataTable
        :columns="abnormalColumns"
        :rows="abnormalRows"
        row-key="id"
        :state="abnormalTableState"
        :loading="abnormalStatus === 'loading'"
        :error-text="abnormalError"
        empty-text="暂无异常单"
        empty-art
        :total="abnormalTotal"
        :page="abnormalPage"
        :page-size="abnormalPageSize"
        @retry="loadAbnormal"
        @page-change="setAbnormalPage"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'deadline_at'">
            {{ formatDateTime(String(record.deadline_at ?? '')) }}
          </span>
          <span v-else>{{ cellValue(record, column.key) }}</span>
        </template>

        <template #actions="{ record }">
          <button
            v-if="abnormalCloseEnabled && record.status === 'RESOLVED'"
            type="button"
            class="link-button is-danger"
            @click="closeAbnormalRow(record)"
          >
            关闭异常单
          </button>
        </template>
      </PayDataTable>
    </section>
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}

.abnormal {
  margin-top: 32px;
  padding-top: 20px;
  border-top: 1px solid var(--border);
}

.abnormal__header {
  margin-bottom: 12px;
}

.abnormal__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.abnormal__hint {
  margin: 0;
  font-size: 12px;
  color: var(--pay-color-text-secondary);
}

.field input,
.field select {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.link-button.is-danger {
  color: var(--pay-color-danger);
}

.field--check {
  flex-direction: row;
  align-items: center;
  gap: 6px;
}

.timeline {
  padding: 14px 16px;
  margin: 14px 0 18px;
  background: var(--bg);
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.timeline__title {
  margin: 0 0 8px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.timeline__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-left: 18px;
  margin: 0 0 8px;
}

.timeline__time {
  margin-right: 8px;
  color: var(--ink-3);
  font-variant-numeric: tabular-nums;
}

.timeline__meta {
  margin: 0;
  color: var(--ink-3);
  font-size: 12px;
}
/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */
@keyframes glass-rise {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.glass-page.page-enter {
  animation: glass-rise var(--dur-base, 420ms) var(--ease-out, cubic-bezier(0.22, 0.61, 0.36, 1))
    both;
}

.glass-page :deep(.pay-stat-strip),
.glass-page :deep(.pay-query-form),
.glass-page :deep(.pay-data-table),
.glass-page :deep(.pay-tabs),
.glass-page :deep(.pay-detail-panel),
.glass-page :deep(.pay-page-state),
.glass-page :deep(.form-grid),
.glass-page :deep(.block),
.glass-page :deep(.card) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

.glass-page .page__title,
.glass-page :deep(.pane__title),
.glass-page :deep(.block__title),
.glass-page :deep(.card__title) {
  background: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  background-clip: text;
  color: transparent;
  -webkit-background-clip: text;
}

.glass-page :deep(.pay-stat-strip__item.is-lead) {
  background: var(--brand-gradient-soft, var(--accent-soft));
}

.glass-page :deep(.pay-data-table__table th) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.1));
  backdrop-filter: blur(10px);
}

.glass-page :deep(.pay-data-table__table td) {
  background: transparent;
}

.glass-page :deep(.pay-data-table__table tbody tr:hover td) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
}

.glass-page :deep(.pay-query-form__submit),
.glass-page :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  border-color: transparent;
}

.glass-page :deep(.pay-query-form__submit:hover:not(:disabled)),
.glass-page
  :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid):hover:not(:disabled)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  box-shadow: 0 8px 22px var(--accent-soft, rgba(58, 49, 184, 0.22));
  filter: brightness(1.06);
}

.glass-page :deep(.pay-stat-strip) {
  transition:
    transform var(--dur-base, 240ms) var(--ease-out, ease),
    box-shadow var(--dur-base, 240ms) var(--ease-out, ease);
}

.glass-page :deep(.pay-stat-strip:hover) {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */
.glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
  animation: glass-rise var(--dur-base, 360ms) var(--ease-out, ease) both;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(1)) {
  animation-delay: 30ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(2)) {
  animation-delay: 60ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(3)) {
  animation-delay: 90ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(4)) {
  animation-delay: 120ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(5)) {
  animation-delay: 150ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(6)) {
  animation-delay: 180ms;
}

@media (width <= 720px) {
  .glass-page :deep(.pay-stat-strip) {
    grid-template-columns: 1fr;
  }

  .glass-page :deep(.pay-stat-strip__item + .pay-stat-strip__item)::before {
    display: none;
  }

  .glass-page :deep(.pay-query-form) {
    flex-direction: column;
    align-items: stretch;
  }
}

@media (prefers-reduced-motion: reduce) {
  .glass-page.page-enter,
  .glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
    animation: none;
  }

  .glass-page :deep(.pay-stat-strip) {
    transition: none;
  }
}
/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */
.glass-page :deep(.create),
.glass-page :deep(.form),
.glass-page :deep(.stepbar) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */
.glass-page :deep(.pay-drawer__panel) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
  border-left: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  box-shadow: var(--glass-shadow, 0 24px 60px rgba(15, 23, 42, 0.2));
  backdrop-filter: blur(22px) saturate(1.2);
}

.glass-page :deep(.pay-drawer__scrim) {
  background: var(--scrim, rgba(5, 9, 20, 0.42));
  backdrop-filter: blur(4px);
}

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */
.glass-page :deep(.pay-query-form:focus-within) {
  border-color: var(--glass-border, rgba(255, 255, 255, 0.28));
  box-shadow:
    var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14)),
    0 0 0 3px var(--accent-soft, rgba(58, 49, 184, 0.18));
}

@media (width <= 720px) {
  .glass-page .page__header {
    flex-direction: column;
  }

  .glass-page .page__actions,
  .glass-page .page__header-actions {
    align-items: flex-start;
    justify-content: flex-start;
    width: 100%;
  }
}

</style>
