<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatMoney, displayValue, statusLabel } from '@pos-web/shared'
import {
  DictText,
  PayAmount,
  PayQueryForm,
  PayDataTable,
  PayDetailPanel,
  PayStatStrip,
  PayStatusTag,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn,
  PayModal
} from '@pos-web/ui'
import {
  fetchPlanDetail,
  fetchPlans,
  savePlan,
  type SaasPlan,
  type SaasPlanRequest
} from '@/api/saas'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'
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

const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter<SaasPlan>(
  rows,
  {
    searchable: (row) => [row.plan_no, row.plan_name, row.tier],
    statusOf: (row) => row.status
  }
)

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
    { label: '套餐号', value: statusLabel('saasPlan', value.plan_no as string | null) },
    { label: '名称', value: value.plan_name },
    { label: '档位', value: statusLabel('planTier', value.tier as string | null) },
    { label: '月笔数额度', value: displayValue(value.quota_txn) },
    { label: '商户数上限', value: displayValue(value.quota_mch) },
    {
      label: '号源数上限',
      value: value.quota_source === null ? '不限' : String(value.quota_source)
    },
    { label: 'SLA 档', value: value.sla_level || '—' },
    { label: '支持档', value: value.support_level || '—' },
    { label: '价格', value: formatMoney({ amountFen: value.price }) },
    { label: '状态', value: statusLabel('account', value.status) },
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
  <section class="page page-enter">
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

    <PayModal
      :open="showForm"
      :title="editing ? '编辑套餐' : '新建套餐'"
      subtitle="配置套餐额度、档位、价格与菜单权限范围"
      width="xl"
      @close="showForm = false"
    >
      <PlanForm
        :key="editing?.plan_no ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="save"
        @cancel="showForm = false"
      />
    </PayModal>

    <PayDetailPanel
      v-if="detail"
      title="套餐详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    
    <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="套餐号 / 名称 / 档位"
          aria-label="按套餐号、名称或档位搜索"
        />
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="page__info">当前没有匹配的套餐。可以清空关键字重试。</p>
    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="visibleRows"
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
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <DictText
          v-else-if="column.key === 'tier'"
          kind="planTier"
          :code="record['tier'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'plan_no'"
          kind="saasPlan"
          :code="record['plan_no'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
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

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
