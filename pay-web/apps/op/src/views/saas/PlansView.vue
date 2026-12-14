<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatMoney } from '@pos-web/shared'
import {
  PayAmount,
  PayDataTable,
  PayDetailPanel,
  PayStatStrip,
  PayStatusTag,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  fetchPlanDetail,
  fetchPlans,
  savePlan,
  type SaasPlan,
  type SaasPlanRequest
} from '@/api/saas'
import { session } from '@/stores/instance'
import PlanForm from './PlanForm.vue'

/** P-OP-10 套餐档位（saas.plan.read）；列表/详情/新建编辑。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('saas.plan.read')
const canDetail = auth.can('saas.plan.detail')
const canWrite = auth.can('saas.plan.write') && !readonly

const { rows, status: listStatus, errorMessage, load } = useList<SaasPlan>(fetchPlans)
const detail = ref<SaasPlan | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showForm = ref(false)
const editing = ref<SaasPlan | null>(null)
const saving = ref(false)

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const active = all.filter((row) => row.status === 'ACTIVE').length
  return [
    { label: '套餐档位', value: String(all.length), unit: '个', hint: '当前已加载的套餐' },
    { label: '启用中', value: String(active), unit: '个', tone: active > 0 ? 'up' : 'neutral' },
    { label: '已停用', value: String(all.length - active), unit: '个' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'plan_no', title: '套餐号', dataIndex: 'plan_no', width: 130 },
  { key: 'plan_name', title: '名称', dataIndex: 'plan_name', width: 150 },
  { key: 'tier', title: '档位', dataIndex: 'tier', width: 90 },
  { key: 'quota_txn', title: '月笔数', dataIndex: 'quota_txn', width: 100, align: 'right' },
  { key: 'quota_mch', title: '商户数', dataIndex: 'quota_mch', width: 90, align: 'right' },
  { key: 'quota_source', title: '号源数', dataIndex: 'quota_source', width: 90, align: 'right' },
  { key: 'price', title: '价格', dataIndex: 'price', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 130 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '套餐号', value: value.plan_no },
    { label: '名称', value: value.plan_name },
    { label: '档位', value: value.tier },
    { label: '月笔数额度', value: String(value.quota_txn) },
    { label: '商户数上限', value: String(value.quota_mch) },
    {
      label: '号源数上限',
      value: value.quota_source === null ? '不限' : String(value.quota_source)
    },
    { label: 'SLA 档', value: value.sla_level || '—' },
    { label: '支持档', value: value.support_level || '—' },
    { label: '价格', value: formatMoney({ amountFen: value.price }) },
    { label: '状态', value: value.status },
    { label: '功能开关', value: value.feature_json || '—' }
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
    detail.value = await fetchPlanDetail(String(row['plan_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  editing.value = rows.value.find((item) => item.plan_no === row['plan_no']) ?? null
  showForm.value = true
}

async function save(payload: SaasPlanRequest): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await savePlan(payload, createIdempotencyKey())
    showForm.value = false
    editing.value = null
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
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">套餐档位</h1>
        <p class="page__hint">列表/详情/新建编辑；席位计价固定不含。</p>
      </div>
      <button v-if="canWrite" type="button" class="primary-button" @click="openCreate">
        新建套餐
      </button>
    </header>

    <PayStatStrip :items="stats" label="套餐概览" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PlanForm
      v-if="showForm"
      :key="editing?.plan_no ?? 'new'"
      :initial="editing"
      :saving="saving"
      @submit="save"
      @cancel="showForm = false"
    />

    <PayDetailPanel
      v-if="detail"
      title="套餐详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="plan_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无套餐"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'price'" :amount-fen="Number(record.price ?? 0)" />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="saasPlan"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'quota_source'">
          {{ record.quota_source === null ? '不限' : record.quota_source }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canWrite" type="button" class="link-button" @click="openEdit(record)">
          编辑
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
