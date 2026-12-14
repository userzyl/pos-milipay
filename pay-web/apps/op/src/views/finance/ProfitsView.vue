<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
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
  billProfit,
  confirmProfit,
  fetchProfitDetail,
  fetchProfitOrders,
  type ProfitOrder
} from '@/api/profit'
import { session } from '@/stores/instance'

/** P-OP-13 服务商分润（finance.profit.read）：列表/详情/出账/确认。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('finance.profit.read')
const canDetail = auth.can('finance.profit.detail')
const canBill = auth.can('finance.profit.bill') && !readonly
const canConfirm = auth.can('finance.profit.write') && !readonly

const filters = reactive({ tenant_id: '' })
const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<ProfitOrder>(() => fetchProfitOrders({ tenant_id: filters.tenant_id || undefined }))
const detail = ref<ProfitOrder | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const notify = ref('')
const billTarget = ref<ProfitOrder | null>(null)
const payChannel = ref('')
const submitting = ref(false)

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const pending = all.filter((row) => row.status === 'CALCULATED' || row.status === 'PENDING').length
  const confirmed = all.filter((row) => row.status === 'CONFIRMED').length
  const billed = all.filter((row) => row.status === 'BILLED' || row.status === 'PAID').length
  return [
    { label: '本页分润单', value: String(all.length), unit: '张' },
    { label: '待确认', value: String(pending), unit: '张', tone: pending > 0 ? 'warn' : 'neutral' },
    { label: '已确认', value: String(confirmed), unit: '张', tone: confirmed > 0 ? 'up' : 'neutral' },
    { label: '已出账', value: String(billed), unit: '张' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'profit_no', title: '分润单号', dataIndex: 'profit_no', width: 170 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 100 },
  { key: 'sp_no', title: '服务商', dataIndex: 'sp_no', width: 120 },
  { key: 'base_amount', title: '基数', dataIndex: 'base_amount', width: 120, align: 'right' },
  { key: 'rate_bp', title: '费率(bp)', dataIndex: 'rate_bp', width: 90, align: 'right' },
  { key: 'amount', title: '分润额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 190 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '分润单号', value: value.profit_no },
    { label: '租户', value: value.tenant_id },
    { label: '账期', value: value.period },
    { label: '服务商', value: value.sp_no || '—' },
    { label: '代理层级', value: String(value.agent_level) },
    { label: '分润基数', value: formatMoney({ amountFen: value.base_amount }) },
    { label: '费率(bp)', value: String(value.rate_bp) },
    { label: '分润额', value: formatMoney({ amountFen: value.amount }) },
    { label: '规则版本', value: value.rule_version || '—' },
    { label: '校验和', value: String(value.sum_check) },
    { label: '状态', value: value.status },
    { label: '确认人', value: value.confirmed_by || '—' },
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

function onSearch(): void {
  void load()
}

function onReset(): void {
  filters.tenant_id = ''
  void load()
}

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchProfitDetail(
      String(row['tenant_id'] ?? ''),
      String(row['profit_no'] ?? '')
    )
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

function canConfirmRow(status: string): boolean {
  return status === 'CALCULATED' || status === 'PENDING'
}

function canBillRow(status: string): boolean {
  return status === 'CONFIRMED'
}

function openBill(row: Record<string, unknown>): void {
  const found = rows.value.find((item) => item.profit_no === row['profit_no'])
  billTarget.value = found ?? null
  payChannel.value = ''
  notify.value = ''
}

async function submitBill(): Promise<void> {
  const target = billTarget.value
  if (!target) return
  if (!payChannel.value.trim()) {
    actionError.value = '请填写打款通道'
    return
  }
  if (!window.confirm(`确认对分润单 ${target.profit_no} 出账？`)) return
  submitting.value = true
  actionError.value = ''
  notify.value = ''
  try {
    const bill = await billProfit(
      {
        tenant_id: target.tenant_id,
        profit_no: target.profit_no,
        pay_channel: payChannel.value.trim()
      },
      createIdempotencyKey()
    )
    notify.value = `已出账：账单 ${bill.bill_no}，金额 ${formatMoney({ amountFen: bill.amount })}`
    billTarget.value = null
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    submitting.value = false
  }
}

async function confirm(row: Record<string, unknown>): Promise<void> {
  const profitNo = String(row['profit_no'] ?? '')
  if (!window.confirm(`确认分润单 ${profitNo}？确认后进入打款链路。`)) return
  actionError.value = ''
  notify.value = ''
  submitting.value = true
  try {
    await confirmProfit(
      { tenant_id: String(row['tenant_id'] ?? ''), profit_no: profitNo },
      createIdempotencyKey()
    )
    notify.value = `分润单 ${profitNo} 已确认`
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">服务商分润</h1>
        <p class="page__hint">分润单查询、明细核对、出账与确认；出账只生成打款账单，不直接动账。</p>
      </div>
    </header>

    <PayStatStrip :items="stats" label="分润概览" />

    <p v-if="notify" class="page__info">{{ notify }}</p>

    <form v-if="billTarget" class="form-grid" @submit.prevent="submitBill">
      <label class="field">
        <span>分润单</span>
        <input :value="billTarget.profit_no" readonly />
      </label>
      <label class="field">
        <span>分润金额</span>
        <input :value="formatMoney({ amountFen: billTarget.amount })" readonly />
      </label>
      <label class="field">
        <span>打款通道</span>
        <input v-model="payChannel" placeholder="如 WX / ALIPAY / UNIONPAY" />
      </label>
      <div class="form-actions">
        <button type="submit" class="button" :disabled="submitting">提交出账</button>
        <button type="button" class="button is-ghost" @click="billTarget = null">取消</button>
      </div>
    </form>

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="可选" />
      </label>
    </PayQueryForm>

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
      empty-art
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
        <button
          v-if="canConfirm && canConfirmRow(String(record.status ?? ''))"
          type="button"
          class="link-button"
          :disabled="submitting"
          @click="confirm(record)"
        >
          确认
        </button>
        <button
          v-if="canBill && canBillRow(String(record.status ?? ''))"
          type="button"
          class="link-button"
          @click="openBill(record)"
        >
          出账
        </button>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.field input {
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
