<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ListStatus } from '@pos-web/access'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayDataTable, PayStatusTag, type PayTableColumn, PayModal } from '@pos-web/ui'
import { changeMchAppStatus, rotateMchApp, saveMchApp, type MchAppRow } from '@/api/mch'
import { session } from '@/stores/instance'
import MchAppForm from '../MchAppForm.vue'

/**
 * 子页一：应用列表（08 §4.1 表一）。
 *
 * 只显密钥末 4 位；密钥明文只在生成/轮换结果里出现一次，关闭即不可再查。
 */
const props = defineProps<{
  rows: readonly MchAppRow[]
  status: ListStatus
  errorMessage: string
}>()

const emit = defineEmits<{ reload: [] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canWrite = auth.can('mch.app.write') && !readonly
const canRotate = auth.can('mch.app.rotate') && !readonly
const canStatus = auth.can('mch.app.status') && !readonly

const showForm = ref(false)
const editing = ref<MchAppRow | null>(null)
const saving = ref(false)
const actionError = ref('')
const secretInfo = ref('')

const state = computed(() => (auth.can('mch.app.read') ? props.status : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'appId', title: '应用 ID', dataIndex: 'appId', width: 160 },
  { key: 'appName', title: '名称', dataIndex: 'appName', width: 150 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'signType', title: '签名方式', dataIndex: 'signType', width: 120 },
  { key: 'secretTail', title: '密钥末 4 位', dataIndex: 'secretTail', width: 110 },
  { key: 'webhookStatus', title: '回调状态', dataIndex: 'webhookStatus', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 190 }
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
  editing.value = props.rows.find((item) => item.appId === row['appId']) ?? null
  showForm.value = true
}

async function save(payload: Record<string, unknown>): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await saveMchApp(payload, createIdempotencyKey())
    showForm.value = false
    editing.value = null
    emit('reload')
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function rotate(row: Record<string, unknown>): Promise<void> {
  const appId = String(row['appId'] ?? '')
  if (!window.confirm(`确认轮换应用 ${appId} 的密钥？轮换后旧密钥进入并存期。`)) return
  actionError.value = ''
  secretInfo.value = ''
  try {
    const secret = await rotateMchApp(appId, createIdempotencyKey())
    secretInfo.value = `应用 ${secret.appId} 密钥已轮换，新密钥末 4 位：${secret.secretTail}`
    emit('reload')
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

async function toggle(row: Record<string, unknown>): Promise<void> {
  const appId = String(row['appId'] ?? '')
  const target = String(row['status']) === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  if (!window.confirm(`确认将应用 ${appId} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changeMchAppStatus({ app_id: appId, status: target }, createIdempotencyKey())
    emit('reload')
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}
</script>

<template>
  <div>
    <p v-if="secretInfo" class="page__info">{{ secretInfo }}</p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayModal
      :open="showForm"
      :title="editing ? '编辑应用' : '创建应用'"
      width="lg"
      @close="showForm = false"
    >
      <MchAppForm
        :key="editing?.appId ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="save"
        @cancel="showForm = false"
      />
    </PayModal>

    <div class="pane__actions toolbar">
      <button v-if="canWrite" type="button" class="button" @click="openCreate">新建应用</button>
    </div>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="appId"
      :state="state"
      :loading="status === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无应用，先新建一个再配置回调"
      @retry="emit('reload')"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="app"
          :code="String(record.status ?? '')"
        />
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canWrite" type="button" class="link-button" @click="openEdit(record)">
          编辑
        </button>
        <button v-if="canRotate" type="button" class="link-button" @click="rotate(record)">
          轮换
        </button>
        <button v-if="canStatus" type="button" class="link-button" @click="toggle(record)">
          {{ String(record.status) === 'ACTIVE' ? '停用' : '启用' }}
        </button>
      </template>
    </PayDataTable>
  </div>
</template>

<style scoped>
.toolbar {
  margin-bottom: 12px;
}

.link-button {
  padding: 0;
  margin-right: 8px;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
