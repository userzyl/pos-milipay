<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayDataTable, PayStatusTag, type PayTableColumn, PayModal } from '@pos-web/ui'
import { changeMchStoreStatus, fetchMchStores, saveMchStore, type MchStore } from '@/api/mch'
import { session } from '@/stores/instance'
import MchStoreForm from './MchStoreForm.vue'

/** P-MC-07 门店（mch.store.read）；新增/编辑/停用按权限显示。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('mch.store.read')
const canWrite = auth.can('mch.store.write') && !readonly
const canStatus = auth.can('mch.store.status') && !readonly

const { rows, status: listStatus, errorMessage, load } = useList<MchStore>(fetchMchStores)
const showForm = ref(false)
const editing = ref<MchStore | null>(null)
const saving = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'store_no', title: '门店号', dataIndex: 'store_no', width: 140 },
  { key: 'store_name', title: '名称', dataIndex: 'store_name', width: 170 },
  { key: 'address', title: '地址', dataIndex: 'address', width: 220 },
  { key: 'business_hours', title: '营业时间', dataIndex: 'business_hours', width: 140 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

function openCreate(): void {
  editing.value = null
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  editing.value = rows.value.find((item) => item.store_no === row['store_no']) ?? null
  showForm.value = true
}

async function save(payload: Record<string, unknown>): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await saveMchStore(payload, createIdempotencyKey())
    showForm.value = false
    editing.value = null
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: Record<string, unknown>): Promise<void> {
  const target = String(row['status']) === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  if (!window.confirm(`确认将门店 ${String(row['store_no'])} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changeMchStoreStatus({ id: Number(row['id']), status: target }, createIdempotencyKey())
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
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">门店资料</h1>
        <p class="page__hint">只管理本商户门店；写操作按权限显示。</p>
      </div>
      <button v-if="canWrite" type="button" class="primary-button" @click="openCreate">
        新增门店
      </button>
    </header>

    <PayModal
      :open="showForm"
      :title="editing ? '编辑门店' : '新增门店'"
      width="lg"
      @close="showForm = false"
    >
      <MchStoreForm
        :key="editing?.store_no ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="save"
        @cancel="showForm = false"
      />
    </PayModal>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="store_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无门店"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="account"
          :code="String(record.status ?? '')"
        />
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canWrite" type="button" class="link-button" @click="openEdit(record)">
          编辑
        </button>
        <button v-if="canStatus" type="button" class="link-button" @click="toggle(record)">
          {{ String(record.status) === 'ACTIVE' ? '停用' : '启用' }}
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
</style>
