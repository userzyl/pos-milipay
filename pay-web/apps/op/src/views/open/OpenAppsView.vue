<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, displayValue, statusLabel } from '@pos-web/shared'
import {DictText,
  PayDataTable,
  PayDetailPanel,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
  } from '@pos-web/ui'
import { changeOpenAppStatus, fetchOpenAppDetail, fetchOpenApps, type AppView } from '@/api/open'
import { session } from '@/stores/instance'

/** P-OP-09 开放应用（open.app.read）；列表/详情/启停。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('open.app.read')
const canDetail = auth.can('open.app.detail')
const canStatus = auth.can('open.app.status') && !readonly

const filters = reactive({ tenant_id: '', status: '', keyword: '' })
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
} = usePagedList<AppView>(fetchOpenApps)

const detail = ref<AppView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const active = all.filter((row) => row.status === 'ACTIVE').length
  const disabled = all.filter((row) => row.status === 'DISABLED').length
  return [
    {
      label: '开放应用',
      value: String(total.value),
      unit: '个',
      hint: '按当前筛选条件由服务端统计'
    },
    { label: '本页启用', value: String(active), unit: '个', tone: active > 0 ? 'up' : 'neutral' },
    { label: '本页停用', value: String(disabled), unit: '个' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'app_id', title: '应用 ID', dataIndex: 'app_id', width: 160 },
  { key: 'app_name', title: '名称', dataIndex: 'app_name', width: 160 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 130 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'sign_type', title: '签名方式', dataIndex: 'sign_type', width: 110 },
  { key: 'webhook_status', title: 'Webhook', dataIndex: 'webhook_status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '应用 ID', value: value.app_id },
    { label: '应用名称', value: value.app_name },
    { label: '租户', value: value.tenant_id },
    { label: '商户号', value: value.mch_no || '—' },
    { label: '状态', value: statusLabel('app', value.status) },
    { label: '签名方式', value: value.sign_type || '—' },
    { label: 'Webhook 状态', value: statusLabel('appHealth', value.webhook_status as string | null) }
  ]
})

function queryParams() {
  return {
    tenant_id: filters.tenant_id || undefined,
    status: filters.status || undefined,
    keyword: filters.keyword || undefined
  }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.tenant_id = ''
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
    detail.value = await fetchOpenAppDetail(
      String(row['tenant_id'] ?? ''),
      String(row['app_id'] ?? '')
    )
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function toggleStatus(row: Record<string, unknown>): Promise<void> {
  const appId = String(row['app_id'] ?? '')
  const target = String(row['status']) === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  if (!window.confirm(`确认将应用 ${appId} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changeOpenAppStatus(
      {
        tenant_id: String(row['tenant_id'] ?? ''),
        app_id: appId,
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
      <h1 class="page__title">开放应用</h1>
      <p class="page__hint">开放应用查询、详情与启停。</p>
    </header>

    <PayStatStrip :items="stats" label="开放应用概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="可选" />
      </label>
      <label class="field">
        <span>关键字</span>
        <input v-model="filters.keyword" placeholder="应用 ID/名称" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="ACTIVE">启用</option>
          <option value="DISABLED">停用</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="应用详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="rows"
      row-key="app_id"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无开放应用"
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
          kind="app"
          :code="String(record.status ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <DictText
          v-else-if="column.key === 'webhook_status'"
          kind="appHealth"
          :code="record['webhook_status'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canStatus" type="button" class="link-button" @click="toggleStatus(record)">
          {{ String(record.status) === 'ACTIVE' ? '停用' : '启用' }}
        </button>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.page__header {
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
