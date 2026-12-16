<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {PayDataTable, PayStatStrip, type PayStatItem, type PayTableColumn, PayStatusTag   , PayModal, } from '@pos-web/ui'
import {
  addRiskList,
  fetchRiskLists,
  removeRiskList,
  type RiskListDraft,
  type RiskListEntry
} from '@/api/risk'
import { session } from '@/stores/instance'

/** 风控名单库（08 §3 ⑧、12 §12.2）：黑白名单同一张表，靠 list_type 区分。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('risk.list.read')
const canWrite = auth.can('risk.list.write') && !readonly
const canRemove = auth.can('risk.list.remove') && !readonly

const filters = reactive({ list_type: '', tenant_id: '' })
const { rows, status, errorMessage, load } = useList<RiskListEntry>(() =>
  fetchRiskLists({
    list_type: filters.list_type || undefined,
    tenant_id: filters.tenant_id || undefined
  })
)

const showForm = ref(false)
const saving = ref(false)
const actionError = ref('')
const draft = reactive({
  list_type: 'BLACK',
  object_type: 'MCH',
  object_value: '',
  scope: '',
  tenant_id: '',
  source: '',
  expire_at: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'list_no', title: '名单号', dataIndex: 'list_no', width: 150 },
  { key: 'list_type', title: '类型', dataIndex: 'list_type', width: 90 },
  { key: 'object_type', title: '对象', dataIndex: 'object_type', width: 90 },
  { key: 'object_mask', title: '对象值（脱敏）', dataIndex: 'object_mask', width: 180 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
  { key: 'expire_at', title: '到期', dataIndex: 'expire_at', width: 160 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const black = all.filter((row) => row.list_type === 'BLACK').length
  const white = all.filter((row) => row.list_type === 'WHITE').length
  return [
    { label: '名单总数', value: String(all.length), unit: '条' },
    { label: '黑名单', value: String(black), unit: '条', tone: black > 0 ? 'warn' : 'neutral' },
    { label: '白名单', value: String(white), unit: '条' }
  ]
})

const tableState = computed(() => (canRead ? status.value : 'forbidden'))

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function submit(): Promise<void> {
  if (!draft.object_value) {
    actionError.value = '请填写对象值'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    const payload: RiskListDraft = {
      list_type: draft.list_type,
      object_type: draft.object_type,
      object_value: draft.object_value,
      scope: draft.scope || undefined,
      tenant_id: draft.tenant_id || undefined,
      source: draft.source || undefined,
      expire_at: draft.expire_at || undefined
    }
    await addRiskList(payload, createIdempotencyKey())
    showForm.value = false
    draft.object_value = ''
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function remove(row: Record<string, unknown>): Promise<void> {
  const listNo = String(row['list_no'] ?? '')
  const reason = window.prompt(`移除名单 ${listNo} 的原因（会写入审计）：`)
  if (!reason) return
  actionError.value = ''
  try {
    await removeRiskList(listNo, reason, createIdempotencyKey())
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
  <div class="panel">
    <PayStatStrip :items="stats" label="名单概览" />

    <div class="panel__bar">
      <label class="field">
        <span>名单类型</span>
        <select v-model="filters.list_type" @change="load">
          <option value="">全部</option>
          <option value="BLACK">黑名单</option>
          <option value="WHITE">白名单</option>
        </select>
      </label>
      <label class="field">
        <span>租户</span>
        <input v-model="filters.tenant_id" placeholder="留空查全部" @keyup.enter="load" />
      </label>
      <button v-if="canWrite" type="button" class="button" @click="showForm = !showForm">
        {{ showForm ? '收起' : '新增名单' }}
      </button>
    </div>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayModal
      :open="showForm && canWrite"
      title="新增风险名单"
      width="md"
      @close="showForm = false"
    >
      <div class="form-grid">
      <label class="field">
        <span>名单类型</span>
        <select v-model="draft.list_type">
          <option value="BLACK">黑名单</option>
          <option value="WHITE">白名单</option>
        </select>
      </label>
      <label class="field">
        <span>对象类型</span>
        <select v-model="draft.object_type">
          <option value="MCH">商户</option>
          <option value="CARD">卡号</option>
          <option value="IP">IP</option>
          <option value="DEVICE">设备</option>
          <option value="ACCOUNT">账号</option>
        </select>
      </label>
      <label class="field">
        <span>对象值</span>
        <input v-model="draft.object_value" placeholder="按对象类型填写" />
      </label>
      <label class="field">
        <span>作用域</span>
        <input v-model="draft.scope" placeholder="留空为全局" />
      </label>
      <label class="field">
        <span>租户</span>
        <input v-model="draft.tenant_id" placeholder="留空为平台级" />
      </label>
      <label class="field">
        <span>来源</span>
        <input v-model="draft.source" placeholder="如 人工/模型/监管" />
      </label>
      <label class="field">
        <span>到期时间</span>
        <input v-model="draft.expire_at" placeholder="ISO 时间，留空长期" />
      </label>
      <button type="button" class="button" :disabled="saving" @click="submit">提交</button>
    </div>

    </PayModal>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="list_no"
      :state="tableState"
      :loading="status === 'loading'"
      :error-text="errorMessage"
      empty-text="当前条件下没有名单记录"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'expire_at'">
          {{ record.expire_at ? formatDateTime(record.expire_at as string) : '长期' }}
        </span>
        <span v-else-if="column.key === 'list_type'">
          {{ record.list_type === 'WHITE' ? '白名单' : '黑名单' }}
        </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canRemove" type="button" class="link-button" @click="remove(record)">
          移除
        </button>
      </template>
    </PayDataTable>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel__bar {
  display: flex;
  gap: 12px;
  align-items: end;
  flex-wrap: wrap;
}

.button {
  align-self: end;
  height: 32px;
  padding: 0 14px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: 12px;
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
</style>
