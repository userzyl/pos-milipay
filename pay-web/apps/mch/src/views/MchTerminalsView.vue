<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import { PayDataTable, PayStatusTag, type PayTableColumn, PayModal } from '@pos-web/ui'
import { fetchMchTerminals, saveMchTerminal, unbindMchTerminal, type MchTerminal } from '@/api/mch'
import { session } from '@/stores/instance'
import MchTerminalForm from './MchTerminalForm.vue'

/** P-MC-08 终端（mch.terminal.read）；新增/解绑按权限显示。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('mch.terminal.read')
const canWrite = auth.can('mch.terminal.write') && !readonly
const canUnbind = auth.can('mch.terminal.unbind') && !readonly

const { rows, status: listStatus, errorMessage, load } = useList<MchTerminal>(fetchMchTerminals)
const showForm = ref(false)
const saving = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'terminal_no', title: '终端号', dataIndex: 'terminal_no', width: 150 },
  { key: 'store_no', title: '门店号', dataIndex: 'store_no', width: 140 },
  { key: 'device_type', title: '设备类型', dataIndex: 'device_type', width: 110 },
  { key: 'bind_status', title: '绑定状态', dataIndex: 'bind_status', width: 100 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'last_online_at', title: '最后在线', dataIndex: 'last_online_at', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 100 }
]

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function save(payload: Record<string, unknown>): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await saveMchTerminal(payload, createIdempotencyKey())
    showForm.value = false
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function unbind(row: Record<string, unknown>): Promise<void> {
  const terminalNo = String(row['terminal_no'] ?? '')
  if (!window.confirm(`确认解绑终端 ${terminalNo}？`)) return
  actionError.value = ''
  try {
    await unbindMchTerminal(Number(row['id']), createIdempotencyKey())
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
        <h1 class="page__title">终端状态</h1>
        <p class="page__hint">只管理本商户终端；不展示 SN 密文。</p>
      </div>
      <button v-if="canWrite" type="button" class="primary-button" @click="showForm = !showForm">
        {{ showForm ? '收起' : '新增终端' }}
      </button>
    </header>

    <PayModal
      :open="showForm"
      title="新增终端"
      width="md"
      @close="showForm = false"
    >
      <MchTerminalForm v-if="showForm" :saving="saving" @submit="save" @cancel="showForm = false" />
    </PayModal>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="terminal_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无终端"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="account"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'last_online_at'">
          {{ formatDateTime(String(record.last_online_at ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canUnbind" type="button" class="link-button" @click="unbind(record)">
          解绑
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
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
