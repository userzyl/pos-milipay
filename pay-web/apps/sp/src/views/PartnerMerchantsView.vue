<script setup lang="ts">
import { computed, onMounted, reactive } from 'vue'
import { usePagedList } from '@pos-web/access'
import {
  PayDataTable,
  PayDetailPanel,
  PayQueryForm,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn,
  PayModal
} from '@pos-web/ui'
import { fetchPartnerMerchants, type PartnerMchView } from '@/api/partner'
import { session } from '@/stores/instance'
import MerchantActionForm from './MerchantActionForm.vue'
import { usePartnerMerchantActions } from '@/composables/usePartnerMerchantActions'

/** P-SP-02 名下商户（sp.merchant.read）；代进件/审核/变更。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('sp.merchant.read')
const canDetail = auth.can('sp.merchant.detail')
const canApply = auth.can('sp.merchant.apply') && !readonly
const canReview = auth.can('sp.merchant.review') && !readonly
const canChange = auth.can('sp.merchant.change') && !readonly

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
} = usePagedList<PartnerMchView>(fetchPartnerMerchants)

const {
  detail,
  detailLoading,
  actionError,
  formMode,
  saving,
  openDetail,
  canReviewRow,
  review,
  submitForm
} = usePartnerMerchantActions({ canApply, canReview, canChange, reload: load })

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 150 },
  { key: 'mch_name', title: '名称', dataIndex: 'mch_name', width: 170 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'entry_mode', title: '入口', dataIndex: 'entry_mode', width: 90 },
  { key: 'apply_step', title: '进件步骤', dataIndex: 'apply_step', width: 120 },
  { key: 'apply_status', title: '进件状态', dataIndex: 'apply_status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 220 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '商户号', value: value.mch_no },
    { label: '商户名称', value: value.mch_name },
    { label: '服务商', value: value.sp_no || '—' },
    { label: '入口模式', value: value.entry_mode || '—' },
    { label: '类目', value: value.category_code || '—' },
    { label: '状态', value: value.status },
    { label: '风险等级', value: value.risk_level || '—' },
    { label: '进件单号', value: value.apply_no || '—' },
    { label: '进件步骤', value: value.apply_step || '—' },
    { label: '进件状态', value: value.apply_status || '—' }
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

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">名下商户</h1>
        <p class="page__hint">只显示本服务商名下商户；不显示渠道成本、路由规则或其他服务商数据。</p>
      </div>
      <div class="header-actions">
        <button v-if="canApply" type="button" class="primary-button" @click="formMode = 'apply'">
          代客进件
        </button>
        <button
          v-if="canChange"
          type="button"
          class="secondary-button"
          @click="formMode = 'change'"
        >
          发起变更
        </button>
      </div>
    </header>

    <PayModal
      :open="formMode !== null"
      :title="formMode === 'change' ? '发起商户变更' : '代客进件'"
      width="xl"
      @close="formMode = null"
    >
      <MerchantActionForm
        v-if="formMode"
        :mode="formMode"
        :saving="saving"
        @submit="submitForm"
        @cancel="formMode = null"
      />
    </PayModal>

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>关键字</span>
        <input v-model="filters.keyword" placeholder="商户号/名称" />
      </label>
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

    <PayDetailPanel
      v-if="detail"
      title="商户详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="rows"
      row-key="mch_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无商户"
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="merchant"
          :code="String(record.status ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'apply_step'"
          kind="applyment"
          :code="String(record.apply_step ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'apply_status'"
          kind="applyment"
          :code="String(record.apply_status ?? '')"
        />
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <template v-if="canReviewRow(record)">
          <button type="button" class="link-button" @click="review(record, 'APPROVE')">通过</button>
          <button type="button" class="link-button is-danger" @click="review(record, 'REJECT')">
            驳回
          </button>
        </template>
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

.header-actions {
  display: flex;
  gap: 8px;
}

.primary-button,
.secondary-button {
  padding: 6px 16px;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.primary-button {
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
}

.secondary-button {
  color: var(--pay-color-primary);
  background: var(--bg);
  border: 1px solid var(--pay-color-primary);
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
</style>
