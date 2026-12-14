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
import { fetchBillDetail, fetchBills, markBillPaid, type SaasBill } from '@/api/saas'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'

/** P-OP-15 月度账单（saas.bill.page）；列表/详情/确认支付。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('saas.bill.page')
const canDetail = auth.can('saas.bill.detail')
const canPaid = auth.can('saas.bill.paid') && !readonly

const filters = reactive({ tenant_id: '', status: '', period: '' })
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
} = usePagedList<SaasBill>(fetchBills)

const detail = ref<SaasBill | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const unpaid = all.filter((row) => row.status === 'UNPAID').length
  const overdue = all.filter((row) => row.status === 'OVERDUE').length
  const paid = all.filter((row) => row.status === 'PAID').length
  return [
    {
      label: '账单总数',
      value: String(total.value),
      unit: '张',
      hint: '按当前筛选条件由服务端统计'
    },
    { label: '本页待付', value: String(unpaid), unit: '张', tone: unpaid > 0 ? 'warn' : 'neutral' },
    { label: '本页逾期', value: String(overdue), unit: '张', tone: overdue > 0 ? 'down' : 'neutral' },
    { label: '本页已付', value: String(paid), unit: '张', tone: paid > 0 ? 'up' : 'neutral' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'bill_no', title: '账单号', dataIndex: 'bill_no', width: 160 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 100 },
  { key: 'plan_no', title: '套餐', dataIndex: 'plan_no', width: 110 },
  { key: 'payable', title: '应付', dataIndex: 'payable', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'due_at', title: '到期日', dataIndex: 'due_at', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '账单号', value: value.bill_no },
    { label: '租户', value: value.tenant_id },
    { label: '账期', value: value.period },
    { label: '套餐', value: value.plan_no },
    { label: '原始金额', value: formatMoney({ amountFen: value.amount }) },
    { label: '优惠', value: formatMoney({ amountFen: value.discount }) },
    { label: '应付', value: formatMoney({ amountFen: value.payable }) },
    { label: '状态', value: value.status },
    { label: '到期日', value: formatDateTime(value.due_at) },
    { label: '支付时间', value: formatDateTime(value.paid_at) }
  ]
})

function queryParams() {
  return {
    tenant_id: filters.tenant_id || undefined,
    status: filters.status || undefined,
    period: filters.period || undefined
  }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.tenant_id = ''
  filters.status = ''
  filters.period = ''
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
    detail.value = await fetchBillDetail(
      String(row['tenant_id'] ?? ''),
      String(row['bill_no'] ?? '')
    )
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function markPaid(row: Record<string, unknown>): Promise<void> {
  const billNo = String(row['bill_no'] ?? '')
  if (!window.confirm(`确认账单 ${billNo} 已支付？`)) return
  actionError.value = ''
  try {
    await markBillPaid(
      {
        tenant_id: String(row['tenant_id'] ?? ''),
        bill_no: billNo
      },
      createIdempotencyKey()
    )
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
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
        <h1 class="page__title">月度账单</h1>
        <p class="page__hint">订阅账单查询与确认支付。</p>
      </div>
      <ExportButton
        path="/v1/admin/govern/saas/bills/export"
        permission="saas.bill.export"
        export-type="订阅账单"
        label="导出账单"
        :query="{ tenant_id: filters.tenant_id || undefined, status: filters.status || undefined }"
      />
    </header>

    <PayStatStrip :items="stats" label="账单概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="精确匹配" />
      </label>
      <label class="field">
        <span>账期</span>
        <input v-model="filters.period" placeholder="YYYY-MM" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="UNPAID">待支付</option>
          <option value="OVERDUE">已逾期</option>
          <option value="PAID">已支付</option>
          <option value="VOID">已作废</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="账单详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="bill_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无账单"
      empty-art
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'payable'" :amount-fen="Number(record.payable ?? 0)" />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="saasBill"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'due_at'">
          {{ formatDateTime(String(record.due_at ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button
          v-if="canPaid && (record.status === 'UNPAID' || record.status === 'OVERDUE')"
          type="button"
          class="link-button"
          @click="markPaid(record)"
        >
          确认支付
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
  margin-right: 10px;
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
