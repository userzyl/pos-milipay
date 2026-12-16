<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatMoney, displayValue, statusLabel } from '@pos-web/shared'
import {PayDataTable,
  PayDetailPanel,
  PayDrawer,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
  } from '@pos-web/ui'
import {
  fetchServiceProviderDetail,
  fetchServiceProviders,
  reviewServiceProvider,
  type SpView
} from '@/api/sp'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'
import SpOnboardView from './SpOnboardView.vue'

/** P-OP-02 服务商管理（sp.profile.read）；列表/详情/启用停用/页内入驻。 */
const auth = session().auth
/** 服务商入驻弹窗：复用 SpOnboardView 的五步表单，不再跳独立页。 */
const onboardOpen = ref(false)
const readonly = auth.readonly === true
const canPage = auth.can('sp.profile.read')
const canDetail = auth.can('sp.profile.detail')
const canCreate = auth.can('sp.profile.create') && !readonly
const canReview = auth.can('sp.profile.review') && !readonly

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
} = usePagedList<SpView>(fetchServiceProviders)

const detail = ref<SpView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const enabled = all.filter((row) => row.status === 'ENABLED').length
  const disabled = all.filter((row) => row.status === 'DISABLED').length
  return [
    {
      label: '服务商总数',
      value: String(total.value),
      unit: '家',
      hint: '按当前筛选条件由服务端统计'
    },
    { label: '本页启用', value: String(enabled), unit: '家', tone: enabled > 0 ? 'up' : 'neutral' },
    { label: '本页停用', value: String(disabled), unit: '家' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'sp_no', title: '服务商号', dataIndex: 'sp_no', width: 140 },
  { key: 'sp_name', title: '名称', dataIndex: 'sp_name', width: 170 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'agent_level', title: '代理层级', dataIndex: 'agent_level', width: 90, align: 'right' },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '服务商号', value: value.sp_no },
    { label: '名称', value: value.sp_name },
    { label: '租户', value: value.tenant_id },
    { label: '状态', value: statusLabel('serviceProvider', value.status) },
    { label: '代理层级', value: displayValue(value.agent_level) },
    { label: '上级服务商', value: value.parent_sp_no || '—' },
    { label: '保证金', value: formatMoney({ amountFen: value.guarantee_amount }) },
    { label: '联系人手机', value: value.contact_mobile_mask || '—' }
  ]
})

function queryParams() {
  return {
    status: filters.status || undefined,
    keyword: filters.keyword || undefined
  }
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

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchServiceProviderDetail(
      String(row['tenant_id'] ?? ''),
      String(row['sp_no'] ?? '')
    )
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function review(row: Record<string, unknown>): Promise<void> {
  const spNo = String(row['sp_no'] ?? '')
  const target = String(row['status']) === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  if (!window.confirm(`确认将服务商 ${spNo} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await reviewServiceProvider(
      {
        tenant_id: String(row['tenant_id'] ?? ''),
        no: spNo,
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
  <section class="page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">服务商管理</h1>
        <p class="page__hint">服务商查询、详情与启停；商务与财务资料见服务商端「商务与财务」。</p>
      </div>
      <div class="page__actions">
        <ExportButton
          path="/v1/admin/sp/export"
          permission="sp.profile.export"
          export-type="服务商"
          label="导出服务商"
          :query="{ status: filters.status || undefined }"
        />
        <button
          v-if="canCreate"
          type="button"
          class="button"
          @click="onboardOpen = true"
        >
          服务商入驻
        </button>
      </div>
    </header>

    <PayStatStrip :items="stats" label="服务商概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>关键字</span>
        <input v-model="filters.keyword" placeholder="服务商号/名称" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="ENABLED">启用</option>
          <option value="DISABLED">停用</option>
          <option value="CLEARED">清退</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="服务商详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="rows"
      row-key="sp_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无服务商"
      empty-art
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="serviceProvider"
          :code="String(record.status ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canReview" type="button" class="link-button" @click="review(record)">
          {{ String(record.status) === 'ENABLED' ? '停用' : '启用' }}
        </button>
      </template>
    </PayDataTable>

    <!-- 服务商入驻：页内弹窗复用独立页的表单；独立路由仍保留供旧书签兼容 -->
    <PayDrawer
      :open="onboardOpen"
      title="新建服务商"
      subtitle="提交资质 → 审核主体 → 建号 → 分配渠道号源 → 签约与保证金 → 置启用"
      width="lg"
      @close="onboardOpen = false"
    >
      <SpOnboardView />
    </PayDrawer>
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

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
