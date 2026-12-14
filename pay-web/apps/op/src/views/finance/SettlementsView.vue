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
  PayTabs,
  type PayDetailItem,
  type PayStatItem,
  type PayTabItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  confirmAdminSettlement,
  fetchAdminSettlementDetail,
  fetchAdminSettlements,
  fetchReconBatches,
  type AdminSettleOrder,
  type ReconBatchView
} from '@/api/settle'
import SettleGeneratePanel from './settle/SettleGeneratePanel.vue'
import SettlePayoutPanel from './SettlePayoutPanel.vue'
import SettleReconPanel from './SettleReconPanel.vue'
import SettleAccountPanel from './SettleAccountPanel.vue'
import SettleInvoicePanel from './SettleInvoicePanel.vue'
import SettleSplitPanel from './SettleSplitPanel.vue'
import SettleGuaranteePanel from './SettleGuaranteePanel.vue'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'

/**
 * P-OP-07 平台结算单（列表/详情/确认），并把划付、差异池、账户、发票与调账收进同一页签组。
 *
 * 确认仅对 CALCULATED 状态开放，且需 finance.settlement.confirm 与写态；
 * 对账批次只读，需 finance.recon.read。每个页签按自己的权限码决定显隐（08 §8.1）。
 */
const auth = session().auth
const canPage = auth.can('finance.settlement.read')
const canDetail = auth.can('finance.settlement.detail')
const canConfirm = auth.can('finance.settlement.confirm')
const canRecon = auth.can('finance.recon.read')
const readonly = auth.readonly === true

const tab = ref('settle')

const tabs = computed<readonly PayTabItem[]>(() => {
  const items: PayTabItem[] = []
  if (canPage) items.push({ key: 'settle', label: '结算单' })
  if (auth.can('finance.payout.read')) items.push({ key: 'payout', label: '划付' })
  if (auth.can('finance.recon.diffread')) items.push({ key: 'diff', label: '差异池' })
  if (auth.can('finance.settlement.balanceread') || auth.can('finance.settlement.flowread')) {
    items.push({ key: 'account', label: '账户' })
  }
  if (auth.can('finance.invoice.read')) items.push({ key: 'invoice', label: '发票与调账' })
  if (auth.can('finance.split.create')) items.push({ key: 'split', label: '分账' })
  if (auth.can('finance.settlement.write')) items.push({ key: 'guarantee', label: '保证金' })
  return items
})

const filters = reactive({ tenant_id: '' })
const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<AdminSettleOrder>(() =>
  fetchAdminSettlements({ tenant_id: filters.tenant_id || undefined })
)


/**
 * 生成结算单时的租户候选：从已加载的结算单里取去重租户。
 *
 * 不从别处再拉一次租户列表，原因很实际——生成结算单只对"本期已有结算数据"
 * 的租户有意义；把全平台租户都列出来会让人选到一个根本没交易的租户，
 * 然后收到"未达最低结算额"的阻断，白跑一趟。
 */
const tenantOptions = computed(() =>
  [...new Set(rows.value.map((row) => row.tenant_id))]
    .filter(Boolean)
    .map((tenantId) => ({ tenant_id: tenantId, tenant_name: tenantId }))
)

/** 生成成功后刷新列表，让新单立刻出现在下面。 */
function onGenerated(message: string): void {
  actionError.value = ''
  actionHint.value = message
  void load()
}

const detail = ref<AdminSettleOrder | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const actionHint = ref('')
const confirming = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))
const detailEnabled = computed(() => canDetail)
const confirmEnabled = computed(() => canConfirm && !readonly)

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const calculated = all.filter((row) => row.status === 'CALCULATED').length
  const confirmed = all.filter((row) => row.status === 'CONFIRMED' || row.status === 'PAID').length
  const items: PayStatItem[] = [
    { label: '本页结算单', value: String(all.length), unit: '张' },
    {
      label: '待确认',
      value: String(calculated),
      unit: '张',
      tone: calculated > 0 ? ('warn' as const) : ('neutral' as const)
    },
    { label: '已确认/已结算', value: String(confirmed), unit: '张', tone: 'up' as const }
  ]
  if (canRecon) {
    items.push({ label: '对账批次', value: String(reconRows.value.length), unit: '批' })
  }
  return items
})

const reconRows = ref<ReconBatchView[]>([])
const reconStatus = ref<'idle' | 'loading' | 'ready' | 'error'>('idle')
const reconError = ref('')
const reconState = computed<'ready' | 'error'>(() =>
  reconStatus.value === 'error' ? 'error' : 'ready'
)

const columns: readonly PayTableColumn[] = [
  { key: 'settle_no', title: '结算单号', dataIndex: 'settle_no', width: 190 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 120 },
  { key: 'gross', title: '交易总额', dataIndex: 'gross', width: 130, align: 'right' },
  { key: 'net', title: '净额', dataIndex: 'net', width: 130, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 130 }
]

const reconColumns: readonly PayTableColumn[] = [
  { key: 'batch_no', title: '批次号', dataIndex: 'batch_no', width: 190 },
  { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 100 },
  { key: 'settle_date', title: '结算日', dataIndex: 'settle_date', width: 110 },
  { key: 'round_no', title: '轮次', dataIndex: 'round_no', width: 70 },
  { key: 'file_rows', title: '渠道笔数', dataIndex: 'file_rows', width: 100, align: 'right' },
  {
    key: 'platform_amount',
    title: '平台金额',
    dataIndex: 'platform_amount',
    width: 130,
    align: 'right'
  },
  { key: 'diff_cnt', title: '差异笔数', dataIndex: 'diff_cnt', width: 100, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 120 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '结算单号', value: value.settle_no },
    { label: '租户', value: value.tenant_id },
    { label: '账期', value: value.period },
    { label: '周期', value: value.cycle || '—' },
    { label: '交易总额', value: formatMoney({ amountFen: value.gross }) },
    { label: '手续费', value: formatMoney({ amountFen: value.fee }) },
    { label: '退款', value: formatMoney({ amountFen: value.refund_amt }) },
    { label: '调整', value: formatMoney({ amountFen: value.adjust_amt }) },
    { label: '净额', value: formatMoney({ amountFen: value.net }) },
    { label: '状态', value: value.status },
    { label: '确认人', value: value.confirmed_by || '—' },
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
    detail.value = await fetchAdminSettlementDetail(
      String(row['tenant_id'] ?? ''),
      String(row['settle_no'] ?? '')
    )
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function confirmRow(row: Record<string, unknown>): Promise<void> {
  const settleNo = String(row['settle_no'] ?? '')
  const tenantId = String(row['tenant_id'] ?? '')
  if (!tenantId || !settleNo) {
    actionError.value = '确认结算需要租户 ID 与结算单号'
    return
  }
  if (!window.confirm(`确认结算单 ${settleNo}？确认后状态变为 CONFIRMED。`)) return
  actionError.value = ''
  confirming.value = settleNo
  try {
    await confirmAdminSettlement(
      { tenant_id: tenantId, settle_no: settleNo },
      createIdempotencyKey()
    )
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    confirming.value = ''
  }
}

async function loadRecon(): Promise<void> {
  reconStatus.value = 'loading'
  reconError.value = ''
  try {
    reconRows.value = await fetchReconBatches()
    reconStatus.value = 'ready'
  } catch (caught) {
    reconStatus.value = 'error'
    reconError.value = errorOf(caught)
  }
}

onMounted(() => {
  void load()
  if (canRecon) void loadRecon()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">结算与资金</h1>
        <p class="page__hint">
          结算单确认后进入划付；差异池按 24 小时强制终态；账户余额的每次变动都必须有流水对应。
        </p>
      </div>
      <ExportButton
        v-if="tab === 'settle'"
        path="/v1/admin/settle/orders/export"
        permission="finance.settlement.export"
        export-type="结算单"
        label="导出结算单"
      />
    </header>

    <PayStatStrip :items="stats" label="结算概览" />

    <SettleGeneratePanel :tenants="tenantOptions" :readonly="!canConfirm" @done="onGenerated" />

    <PayTabs v-if="tabs.length > 1" v-model="tab" :items="tabs" label="结算与资金视图" />

    <template v-if="tab === 'settle'">
      <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
        <label class="field">
          <span>租户 ID</span>
          <input v-model="filters.tenant_id" placeholder="可选" />
        </label>
      </PayQueryForm>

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
        empty-text="暂无结算单"
        readonly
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
          <button
            v-if="detailEnabled"
            type="button"
            class="link-button"
            @click="openDetail(record)"
          >
            详情
          </button>
          <button
            v-if="confirmEnabled && record.status === 'CALCULATED'"
            type="button"
            class="link-button"
            :disabled="confirming === String(record.settle_no)"
            @click="confirmRow(record)"
          >
            确认
          </button>
        </template>
      </PayDataTable>

      <section v-if="canRecon" class="recon">
        <header class="recon__header">
          <h2 class="recon__title">对账批次</h2>
          <button type="button" class="link-button" @click="loadRecon">刷新</button>
        </header>
        <PayDataTable
          :columns="reconColumns"
          :rows="reconRows"
          row-key="batch_no"
          :state="reconState"
          :loading="reconStatus === 'loading'"
          :error-text="reconError"
          empty-text="当前没有对账批次。渠道账单通常在次日凌晨下发，生成批次后会自动出现在这里；若长期为空，请检查渠道授权是否有效。"
          readonly
          @retry="loadRecon"
        >
          <template #bodyCell="{ column, record }">
            <PayAmount
              v-if="column.key === 'platform_amount'"
              :amount-fen="Number(record.platform_amount ?? 0)"
            />
            <PayStatusTag
              v-else-if="column.key === 'status'"
              kind="recon"
              :code="String(record.status ?? '')"
            />
            <span v-else>{{ cellValue(record, column.key) }}</span>
          </template>
        </PayDataTable>
      </section>
    </template>

    <SettlePayoutPanel v-else-if="tab === 'payout'" />
    <SettleReconPanel v-else-if="tab === 'diff'" />
    <SettleAccountPanel v-else-if="tab === 'account'" />
    <SettleInvoicePanel v-else-if="tab === 'invoice'" />
    <SettleSplitPanel v-else-if="tab === 'split'" />
    <SettleGuaranteePanel v-else-if="tab === 'guarantee'" />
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

.recon {
  margin-top: 28px;
}

.recon__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.recon__title {
  margin: 0;
  font-size: 17px;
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
