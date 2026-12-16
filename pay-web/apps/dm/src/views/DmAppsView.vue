<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayDataTable, PayStatusTag, type PayTableColumn, PayModal } from '@pos-web/ui'
import { createDmApp, fetchDmApps, rotateDmApp, type DmApp } from '@/api/dm'
import { session } from '@/stores/instance'
import DmAppForm from './DmAppForm.vue'

/** P-DM-04 应用与对接（dm.app.read）；列表/创建/轮换，密钥只显示末 4 位。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('dm.app.read')
const canCreate = auth.can('dm.app.create') && !readonly
const canRotate = auth.can('dm.app.rotate') && !readonly

const { rows, status: listStatus, errorMessage, load } = useList<DmApp>(fetchDmApps)
const showCreate = ref(false)
const saving = ref(false)
const actionError = ref('')
const secretInfo = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'app_id', title: '应用 ID', dataIndex: 'app_id', width: 160 },
  { key: 'app_name', title: '名称', dataIndex: 'app_name', width: 160 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'sign_type', title: '签名方式', dataIndex: 'sign_type', width: 120 },
  { key: 'notify_url', title: '回调地址', dataIndex: 'notify_url', width: 220 },
  { key: 'scene_codes', title: '场景', dataIndex: 'scene_codes', width: 140 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 110 }
]

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function create(payload: {
  app_id: string
  app_name: string
  notify_url: string
  scene_codes: string
  ip_whitelist: string
}): Promise<void> {
  saving.value = true
  actionError.value = ''
  secretInfo.value = ''
  try {
    const secret = await createDmApp(payload, createIdempotencyKey())
    secretInfo.value = `应用 ${secret.app_id} 已创建，密钥末 4 位：${secret.secret_tail}`
    showCreate.value = false
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function rotate(row: Record<string, unknown>): Promise<void> {
  const appId = String(row['app_id'] ?? '')
  if (!window.confirm(`确认轮换应用 ${appId} 的密钥？旧密钥进入轮换期。`)) return
  actionError.value = ''
  secretInfo.value = ''
  try {
    const secret = await rotateDmApp(appId, createIdempotencyKey())
    secretInfo.value = `应用 ${secret.app_id} 密钥已轮换，新密钥末 4 位：${secret.secret_tail}`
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
        <h1 class="page__title">应用与对接</h1>
        <p class="page__hint">只显示本直连商户应用；密钥只显示末 4 位，创建/轮换亦不回显明文。</p>
      </div>
      <button
        v-if="canCreate"
        type="button"
        class="primary-button"
        @click="showCreate = !showCreate"
      >
        {{ showCreate ? '收起' : '创建应用' }}
      </button>
    </header>

    <PayModal
      :open="showCreate"
      title="创建应用"
      width="md"
      @close="showCreate = false"
    >
      <DmAppForm v-if="showCreate" :saving="saving" @submit="create" @cancel="showCreate = false" />
    </PayModal>

    <p v-if="secretInfo" class="page__info">{{ secretInfo }}</p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="app_id"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无应用"
      @retry="load"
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
        <button v-if="canRotate" type="button" class="link-button" @click="rotate(record)">
          轮换密钥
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

.page__info {
  padding: 8px 12px;
  margin: 0 0 16px;
  color: var(--info);
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  border-radius: var(--pay-radius);
}

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
