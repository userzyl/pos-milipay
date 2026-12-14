<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey } from '@pos-web/shared'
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
import {
  fetchAdminMerchantDetail,
  fetchAdminMerchants,
  reviewAdminMerchant,
  type MchView
} from '@/api/merchant'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'
import ApplymentsPanel from './ApplymentsPanel.vue'
import MchCreatePanel from './mch/MchCreatePanel.vue'
import { fetchServiceProviders } from '@/api/sp'

/** P-OP-03 商户管理（merchant.profile.read）；列表/详情/启用停用 + 进件子面板 + 建档（第 ① 步）。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('merchant.profile.read')
const canDetail = auth.can('merchant.profile.detail')
const canReview = auth.can('merchant.profile.review') && !readonly
const canApplymentRead = auth.can('merchant.applyment.read')
const canApplyReview = auth.can('merchant.apply.review') && !readonly
/** 建档是独立动作（§6.3 ①），与"审核进件"权限不同：能审不等于能建。 */
const canCreate = auth.can('merchant.profile.create') && !readonly

const createOpen = ref(false)
const spOptions = ref<readonly { sp_no: string; sp_name: string }[]>([])

/**
 * 拉服务商清单供建档选择归属。
 *
 * 间连商户**必须有服务商**（与直连固定 0 相反），所以这个下拉不能省。
 * 只在真正打开建档时才拉，避免进页面就多发一个请求。
 */
async function loadSpOptions(): Promise<void> {
  if (spOptions.value.length > 0) return
  try {
    const page = await fetchServiceProviders({ status: 'ENABLED' })
    spOptions.value = page.list.map((row) => ({ sp_no: row.sp_no, sp_name: row.sp_name }))
  } catch {
    // 服务商是必填且必须真实存在，拉不到就保持空列表：
    // 选择框会显示「请选择服务商」并让提交按钮不可点，不会放行一条无归属的建档。
    spOptions.value = []
  }
}

function openCreate(): void {
  createOpen.value = true
  void loadSpOptions()
}

const createNotice = ref('')

function onCreated(mchNo: string, notice: string): void {
  actionError.value = ''
  createNotice.value = `已建档：${mchNo}（草稿）。${notice}`
}

const filters = reactive({ status: '' })
const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<MchView>(() => fetchAdminMerchants({ status: filters.status || undefined }))
const detail = ref<MchView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const active = all.filter((row) => row.status === 'ACTIVE').length
  const applying = all.filter((row) => row.status === 'APPLYING').length
  const stopped = all.filter((row) => row.status === 'SUSPENDED' || row.status === 'CLEARED').length
  return [
    {
      label: '本页商户',
      value: String(all.length),
      unit: '户',
      hint: '当前筛选条件下本页返回的商户数'
    },
    { label: '已开通', value: String(active), unit: '户', tone: active > 0 ? 'up' : 'neutral' },
    { label: '待开通', value: String(applying), unit: '户', tone: applying > 0 ? 'warn' : 'neutral' },
    { label: '停用/注销', value: String(stopped), unit: '户' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 150 },
  { key: 'mch_name', title: '名称', dataIndex: 'mch_name', width: 170 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'sp_no', title: '服务商', dataIndex: 'sp_no', width: 110 },
  { key: 'entry_mode', title: '入口', dataIndex: 'entry_mode', width: 90 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'risk_level', title: '风险等级', dataIndex: 'risk_level', width: 90 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '商户号', value: value.mch_no },
    { label: '商户名称', value: value.mch_name },
    { label: '租户', value: value.tenant_id },
    { label: '服务商', value: value.sp_no || '—' },
    { label: '入口模式', value: value.entry_mode || '—' },
    { label: '类目', value: value.category_code || '—' },
    { label: '状态', value: value.status },
    { label: '风险等级', value: value.risk_level || '—' },
    { label: '最近进件', value: value.apply_no || '—' },
    { label: '进件步骤', value: value.apply_step || '—' },
    { label: '进件状态', value: value.apply_status || '—' }
  ]
})

function onSearch(): void {
  void load()
}

function onReset(): void {
  filters.status = ''
  void load()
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
    detail.value = await fetchAdminMerchantDetail(
      String(row['tenant_id'] ?? ''),
      String(row['mch_no'] ?? '')
    )
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

function reviewTarget(status: string): 'ACTIVE' | 'SUSPENDED' {
  return status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'
}

async function review(row: Record<string, unknown>): Promise<void> {
  const current = String(row['status'] ?? '')
  const target = reviewTarget(current)
  const mchNo = String(row['mch_no'] ?? '')
  if (!window.confirm(`确认将商户 ${mchNo} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await reviewAdminMerchant(
      {
        tenant_id: String(row['tenant_id'] ?? ''),
        no: mchNo,
        status: target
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
        <h1 class="page__title">商户管理</h1>
        <p class="page__hint">商户查询、详情与启停；进件审核在下方处理。</p>
      </div>
      <div class="page__actions">
        <button v-if="canCreate" type="button" class="button" @click="openCreate">新建商户</button>
        <ExportButton
          path="/v1/admin/mch/export"
          permission="merchant.profile.export"
          export-type="商户"
          label="导出商户"
          :query="{ status: filters.status || undefined }"
        />
      </div>
    </header>

    <PayStatStrip :items="stats" label="商户概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="APPLYING">待开通</option>
          <option value="ACTIVE">已开通</option>
          <option value="SUSPENDED">已停用</option>
          <option value="CLEARED">已注销</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="createNotice" class="page__info" role="status">{{ createNotice }}</p>

    <PayDetailPanel
      v-if="detail"
      title="商户详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="mch_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="当前筛选条件下没有商户。商户由「新建商户」建档后走代客进件七步产生，或由服务商代客进件自动生成；若应有数据，请核对状态筛选与数据归属。"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="merchant"
          :code="String(record.status ?? '')"
        />
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canReview" type="button" class="link-button" @click="review(record)">
          {{ String(record.status) === 'ACTIVE' ? '停用' : '启用' }}
        </button>
      </template>
    </PayDataTable>

    <ApplymentsPanel
      v-if="canApplymentRead"
      :can-read="canApplymentRead"
      :can-advance="canApplyReview"
    />

    <MchCreatePanel
      :open="createOpen"
      :sp-options="spOptions"
      :can-create="canCreate"
      @close="createOpen = false"
      @created="onCreated"
    />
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

.page__actions {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}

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
