<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import { PayDataTable, PayStatusTag, type PayTableColumn, PayModal } from '@pos-web/ui'
import {
  changePartnerPromoterStatus,
  createPartnerPromoter,
  fetchPartnerPromoterRelations,
  fetchPartnerPromoters,
  type PartnerPromoter,
  type PartnerPromoterRelation
} from '@/api/partner'

/** P-SP-05 推广员列表/新增/停用/归属关系；只本服务商数据。 */
const props = withDefaults(
  defineProps<{
    canCreate?: boolean
    canStatus?: boolean
    canRelations?: boolean
  }>(),
  { canCreate: true, canStatus: true, canRelations: true }
)

const {
  rows,
  status: listStatus,
  errorMessage,
  total,
  page,
  pageSize,
  load,
  setPage
} = usePagedList<PartnerPromoter>(fetchPartnerPromoters)

const {
  rows: relationRows,
  status: relationStatus,
  errorMessage: relationError,
  total: relationTotal,
  page: relationPage,
  pageSize: relationPageSize,
  search: searchRelations,
  setPage: setRelationPage
} = usePagedList<PartnerPromoterRelation>(fetchPartnerPromoterRelations)

const name = ref('')
const showCreate = ref(false)
const saving = ref(false)
const actionError = ref('')
const relationsOpen = ref(false)
const relationPromoter = ref('')

const columns: readonly PayTableColumn[] = [
  { key: 'promoter_no', title: '推广员号', dataIndex: 'promoter_no', width: 150 },
  { key: 'name', title: '姓名', dataIndex: 'name', width: 120 },
  { key: 'invite_code', title: '邀请码', dataIndex: 'invite_code', width: 110 },
  {
    key: 'bound_mch_count',
    title: '绑定商户',
    dataIndex: 'bound_mch_count',
    width: 90,
    align: 'right'
  },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'joined_at', title: '加入时间', dataIndex: 'joined_at', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

const relationColumns: readonly PayTableColumn[] = [
  { key: 'relation_no', title: '关系号', dataIndex: 'relation_no', width: 150 },
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 150 },
  { key: 'bound_at', title: '绑定时间', dataIndex: 'bound_at', width: 170 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 }
]

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function create(): Promise<void> {
  if (!name.value.trim()) {
    actionError.value = '推广员姓名必填'
    return
  }
  saving.value = true
  actionError.value = ''
  try {
    await createPartnerPromoter(name.value.trim(), createIdempotencyKey())
    name.value = ''
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: Record<string, unknown>): Promise<void> {
  const target = String(row['status']) === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  if (!window.confirm(`确认将推广员 ${String(row['promoter_no'])} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changePartnerPromoterStatus(
      { promoter_no: String(row['promoter_no'] ?? ''), status: target },
      createIdempotencyKey()
    )
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

async function showRelations(row: Record<string, unknown>): Promise<void> {
  relationPromoter.value = String(row['promoter_no'] ?? '')
  relationsOpen.value = true
  await searchRelations({ promoter_no: relationPromoter.value })
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="panel">
    <header class="panel__header">
      <h2 class="panel__title">推广员</h2>
      <button v-if="props.canCreate" type="button" class="primary-button" @click="showCreate = true">新增推广员</button>
    </header>

    <PayModal
      :open="showCreate && props.canCreate"
      title="新增推广员"
      width="sm"
      @close="showCreate = false"
    >
      <form class="create-form" @submit.prevent="create">
        <input v-model="name" placeholder="推广员姓名" />
        <div class="form-actions">
          <button type="button" class="button-ghost" @click="showCreate = false">取消</button>
          <button type="submit" class="primary-button" :disabled="saving">提交</button>
        </div>
      </form>
    </PayModal>

        <p v-if="actionError" class="error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="promoter_no"
      :state="listStatus"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无推广员"
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="account"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'joined_at'">
          {{ formatDateTime(String(record.joined_at ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button
          v-if="props.canRelations"
          type="button"
          class="link-button"
          @click="showRelations(record)"
        >
          归属关系
        </button>
        <button v-if="props.canStatus" type="button" class="link-button" @click="toggle(record)">
          {{ String(record.status) === 'ACTIVE' ? '停用' : '启用' }}
        </button>
      </template>
    </PayDataTable>

    <section v-if="relationsOpen" class="relations">
      <h3 class="relations__title">归属关系：{{ relationPromoter }}</h3>
      <PayDataTable
        :columns="relationColumns"
        :rows="relationRows"
        row-key="relation_no"
        :state="relationStatus"
        :loading="relationStatus === 'loading'"
        :error-text="relationError"
        empty-text="暂无归属关系"
        :total="relationTotal"
        :page="relationPage"
        :page-size="relationPageSize"
        @page-change="setRelationPage"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'bound_at'">
            {{ formatDateTime(String(record.bound_at ?? '')) }}
          </span>
          <span v-else>{{ record[column.key] ?? '—' }}</span>
        </template>
      </PayDataTable>
    </section>
  </section>
</template>

<style scoped>
.panel {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.panel__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.panel__title {
  margin: 0;
  font-size: 16px;
}

.create-form {
  display: flex;
  gap: 8px;
}

.create-form input {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.primary-button {
  padding: 6px 16px;
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--pay-color-danger);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--pay-radius);
}

.relations {
  margin-top: 16px;
}

.relations__title {
  margin: 0 0 8px;
  font-size: 14px;
}
</style>
