<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import {
  PayDetailPanel,
  PayQueryForm,
  PayStatStrip,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import { fetchAdminDirectDetail, fetchAdminDirects, type DirectMchView } from '@/api/merchant'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'
import DmCreateWizard from './dm/DmCreateWizard.vue'
import DmEditPanel from './dm/DmEditPanel.vue'
import DmDeactivatePanel from './dm/DmDeactivatePanel.vue'
import DmMerchantTable from './dm/DmMerchantTable.vue'

/**
 * P-OP-04 直连商户（需求 §7.1）。
 *
 * 本文件是**薄壳**：只做取数、权限判定、把动作转交子组件。
 * 为什么拆成三块而不是一个长页面：建档、变更（五类字段边界不同）、
 * 终止（停用作业单 + 注销前置）回答的是三个不同问题，混在一屏必然超长（H5）。
 * 后端无 dm/sign 等端点，不可用步骤按 L3515 已从向导中收敛。
 *
 * 权限只做减法（H4）：无 `dm.mch.create` 就没有「建档」按钮，
 * 无 `dm.mch.update` 就没有「编辑」文字链——不出现"点了报 403"的入口。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('merchant.direct.read')
const canDetail = auth.can('merchant.direct.detail')
const canCreate = auth.can('dm.mch.create') && !readonly
const canUpdate = auth.can('dm.mch.update') && !readonly
const canDeactivate = auth.can('dm.mch.deactivate') && !readonly
const canClose = auth.can('dm.mch.close') && !readonly
const canTerminate = canDeactivate || canClose
/** 有任一动作才渲染「操作」列；否则整列不出现（H4）。 */
const canAnyAction = computed(
  () => canDetail || canUpdate || canTerminate
)

const filters = reactive({ status: '', keyword: '' })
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
} = usePagedList<DirectMchView>(fetchAdminDirects)

const detail = ref<DirectMchView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const notice = ref('')

const wizardOpen = ref(false)
const editTarget = ref<DirectMchView | null>(null)
const terminateTarget = ref<DirectMchView | null>(null)

/** 无页面权限时整块表格走 forbidden；正常导航路径下入口已不出现。 */
const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const active = all.filter((row) => row.status === 'ACTIVE').length
  const pending = all.filter(
    (row) => row.status === 'PENDING_SIGN' || row.status === 'SIGNED'
  ).length
  const stopped = all.filter((row) => row.status === 'SUSPENDED' || row.status === 'CLEARED').length
  return [
    {
      label: '直连商户',
      value: String(total.value),
      unit: '户',
      hint: '按当前筛选条件由服务端统计'
    },
    { label: '本页已开通', value: String(active), unit: '户', tone: active > 0 ? 'up' : 'neutral' },
    { label: '本页待签约', value: String(pending), unit: '户', tone: pending > 0 ? 'warn' : 'neutral' },
    { label: '本页停用/注销', value: String(stopped), unit: '户' }
  ]
})

const columns = computed<readonly PayTableColumn[]>(() => {
  const base: PayTableColumn[] = [
    { key: 'mch_no', title: '直连商户号', dataIndex: 'mch_no', width: 170 },
    { key: 'mch_name', title: '名称', dataIndex: 'mch_name', width: 180 },
    { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
    { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
    { key: 'settle_mode', title: '结算模式', dataIndex: 'settle_mode', width: 110 },
    { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 100 },
    { key: 'combine_pay_enabled', title: '合单', dataIndex: 'combine_pay_enabled', width: 80 }
  ]
  return canAnyAction.value
    ? [...base, { key: 'actions', title: '操作', dataIndex: 'actions', width: 200 }]
    : base
})

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '直连商户号', value: value.mch_no },
    { label: '商户名称', value: value.mch_name },
    { label: '租户', value: value.tenant_id },
    { label: '状态', value: value.status },
    { label: '结算模式', value: value.settle_mode || '—' },
    { label: '渠道', value: value.channel_code || '—' },
    { label: '合单', value: value.combine_pay_enabled === 1 ? '已开启' : '未开启' }
  ]
})

function queryParams(): Record<string, string | undefined> {
  return { status: filters.status || undefined, keyword: filters.keyword || undefined }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.status = ''
  filters.keyword = ''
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

/** 表格 `record` 是 `Record<string, unknown>`；台账型 prop 需要收窄成视图模型。 */
function asTarget(record: Record<string, unknown>): DirectMchView {
  return {
    tenant_id: String(record['tenant_id'] ?? ''),
    mch_no: String(record['mch_no'] ?? ''),
    mch_name: String(record['mch_name'] ?? ''),
    status: String(record['status'] ?? ''),
    settle_mode: String(record['settle_mode'] ?? ''),
    channel_code: String(record['channel_code'] ?? ''),
    combine_pay_enabled: Number(record['combine_pay_enabled'] ?? 0)
  }
}

async function openDetail(record: Record<string, unknown>): Promise<void> {
  const target = asTarget(record)
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchAdminDirectDetail(target.tenant_id, target.mch_no)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

/** 子组件只回传"发生了什么"；结论一律用服务端 note，页面不自造"成功"文案。 */
function onChanged(note: string): void {
  notice.value = note
  editTarget.value = null
  terminateTarget.value = null
  void load()
}

function onCreated(mchNo: string): void {
  notice.value = `已建档：${mchNo}（状态以服务端返回为准，通常为 PENDING_SIGN）。建档完成不等于已开通，可关闭本抽屉。`
  wizardOpen.value = false
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">直连商户</h1>
        <p class="page__hint">
          直连独立数据域：归属标识固定 0、服务商视图不可见。本端提供<strong
            >建档 → 编辑 → 停用 / 注销</strong
          >；建档结果由服务端返回，完成建档不等于已开通。
        </p>
      </div>
      <div class="page__header-actions">
        <button v-if="canCreate" type="button" class="button" @click="wizardOpen = true">
          建档
        </button>
        <ExportButton
          path="/v1/admin/dm/export"
          permission="merchant.direct.export"
          export-type="直连商户"
          label="导出"
          :query="queryParams()"
        />
      </div>
    </header>

    <PayStatStrip :items="stats" label="直连商户概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>关键字</span>
        <input v-model="filters.keyword" placeholder="商户号/名称" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="PENDING_SIGN">待签约</option>
          <option value="SIGNED">已签约</option>
          <option value="ACTIVE">已开通</option>
          <option value="SUSPENDED">已停用</option>
          <option value="CLEARED">已注销</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <PayDetailPanel
      v-if="detail"
      title="直连商户详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <DmMerchantTable
      :columns="columns"
      :rows="rows"
      :total="total"
      :page="page"
      :page-size="pageSize"
      :loading="listStatus === 'loading'"
      :state="tableState"
      :error-text="errorMessage"
      :can-detail="canDetail"
      :can-update="canUpdate"
      :can-terminate="canTerminate"
      @retry="load"
      @page-change="setPage"
      @detail="openDetail"
      @edit="editTarget = asTarget($event)"
      @terminate="terminateTarget = asTarget($event)"
    />

    <DmCreateWizard
      :open="wizardOpen"
      :can-create="canCreate"
      @close="wizardOpen = false"
      @created="onCreated"
    />

    <DmEditPanel
      :open="editTarget !== null"
      :mch-no="editTarget?.mch_no ?? ''"
      :mch-name="editTarget?.mch_name ?? ''"
      :can-update="canUpdate"
      @close="editTarget = null"
      @saved="onChanged"
    />

    <DmDeactivatePanel
      :open="terminateTarget !== null"
      :mch-no="terminateTarget?.mch_no ?? ''"
      :tenant-id="terminateTarget?.tenant_id ?? ''"
      :mch-name="terminateTarget?.mch_name ?? ''"
      :status="terminateTarget?.status ?? ''"
      :can-deactivate="canDeactivate"
      :can-close="canClose"
      @close="terminateTarget = null"
      @changed="onChanged"
    />
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-4);
}

.page__header-actions {
  display: flex;
  gap: var(--space-2);
  align-items: center;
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
