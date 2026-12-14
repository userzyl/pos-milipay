<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { formatDateTime } from '@pos-web/shared'
import {
  PayDataTable,
  PayDetailPanel,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import { fetchRenewalDetail, fetchRenewals, type RenewalRow } from '@/api/govern'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'

/** P-OP-16 续约推进（saas.renewal.page）；只读列表/详情。 */
const auth = session().auth
const canPage = auth.can('saas.renewal.page')
const canDetail = auth.can('saas.renewal.detail')

const filters = reactive({ tenant_id: '' })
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
} = usePagedList<RenewalRow>(fetchRenewals)

const detail = ref<RenewalRow | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const urgent = all.filter((row) => row.days_left >= 0 && row.days_left <= 7).length
  const month = all.filter((row) => row.days_left > 7 && row.days_left <= 30).length
  const risk = all.filter((row) => Boolean(row.risk_flag)).length
  return [
    {
      label: '90 天内到期',
      value: String(total.value),
      unit: '户',
      hint: '按当前筛选条件由服务端统计'
    },
    { label: '本页 7 天内', value: String(urgent), unit: '户', tone: urgent > 0 ? 'down' : 'neutral' },
    { label: '本页 30 天内', value: String(month), unit: '户', tone: month > 0 ? 'warn' : 'neutral' },
    { label: '本页风险标记', value: String(risk), unit: '户' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
  { key: 'sub_no', title: '订阅号', dataIndex: 'sub_no', width: 160 },
  { key: 'plan_no', title: '套餐', dataIndex: 'plan_no', width: 110 },
  { key: 'end_at', title: '到期日', dataIndex: 'end_at', width: 170 },
  { key: 'days_left', title: '剩余天数', dataIndex: 'days_left', width: 90, align: 'right' },
  { key: 'renewal_stage', title: '续约阶段', dataIndex: 'renewal_stage', width: 100 },
  { key: 'risk_flag', title: '风险标记', dataIndex: 'risk_flag', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '租户', value: value.tenant_id },
    { label: '订阅号', value: value.sub_no },
    { label: '套餐', value: value.plan_no },
    { label: '开始时间', value: formatDateTime(value.start_at) },
    { label: '到期时间', value: formatDateTime(value.end_at) },
    { label: '剩余天数', value: String(value.days_left) },
    { label: '续约阶段', value: value.renewal_stage },
    { label: '风险标记', value: value.risk_flag || '—' },
    { label: '续约结果', value: value.result || '—' }
  ]
})

function queryParams() {
  return { tenant_id: filters.tenant_id || undefined }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.tenant_id = ''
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
    detail.value = await fetchRenewalDetail(
      String(row['tenant_id'] ?? ''),
      String(row['sub_no'] ?? '')
    )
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
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">续约推进</h1>
        <p class="page__hint">90 天内到期订阅一览，便于提前联系续约。</p>
      </div>
      <ExportButton
        path="/v1/admin/govern/saas/renewals/export"
        permission="saas.renewal.export"
        export-type="续约"
        label="导出续约"
        :query="{ tenant_id: filters.tenant_id || undefined }"
      />
    </header>

    <PayStatStrip :items="stats" label="续约概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="可选" />
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="续约详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="sub_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="90 天内暂无到期订阅"
      empty-art
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'renewal_stage'"
          kind="renewalStage"
          :code="String(record.renewal_stage ?? '')"
        />
        <span v-else-if="column.key === 'end_at'">
          {{ formatDateTime(String(record.end_at ?? '')) }}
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
  gap: 16px;
  align-items: flex-start;
  justify-content: space-between;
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
