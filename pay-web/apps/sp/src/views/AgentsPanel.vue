<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayDataTable, PayStatusTag, type PayTableColumn, PayModal } from '@pos-web/ui'
import {
  changePartnerAgentStatus,
  createPartnerAgent,
  fetchPartnerAgents,
  type PartnerAgent
} from '@/api/partner'

/** P-SP-05 代理列表 + 新增/停用；只本服务商数据。 */
const props = withDefaults(
  defineProps<{
    canCreate?: boolean
    canStatus?: boolean
  }>(),
  { canCreate: true, canStatus: true }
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
} = usePagedList<PartnerAgent>(fetchPartnerAgents)
const showCreate = ref(false)
const saving = ref(false)
const actionError = ref('')
const form = reactive({ parent_no: '', child_no: '', level: '1', path: '' })

const columns: readonly PayTableColumn[] = [
  { key: 'relation_no', title: '关系号', dataIndex: 'relation_no', width: 150 },
  { key: 'parent_no', title: '上级', dataIndex: 'parent_no', width: 120 },
  { key: 'child_no', title: '下级', dataIndex: 'child_no', width: 120 },
  { key: 'level', title: '层级', dataIndex: 'level', width: 70, align: 'right' },
  { key: 'invite_code', title: '邀请码', dataIndex: 'invite_code', width: 110 },
  {
    key: 'bound_mch_count',
    title: '绑定商户',
    dataIndex: 'bound_mch_count',
    width: 90,
    align: 'right'
  },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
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

async function create(): Promise<void> {
  const level = Number(form.level)
  if (!form.child_no.trim() || !Number.isSafeInteger(level)) {
    actionError.value = '下级编号与层级必填，层级为整数'
    return
  }
  saving.value = true
  actionError.value = ''
  try {
    await createPartnerAgent(
      {
        parent_no: form.parent_no.trim(),
        child_no: form.child_no.trim(),
        level,
        path: form.path.trim()
      },
      createIdempotencyKey()
    )
    showCreate.value = false
    form.parent_no = ''
    form.child_no = ''
    form.level = '1'
    form.path = ''
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: Record<string, unknown>): Promise<void> {
  const target = String(row['status']) === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  if (!window.confirm(`确认将代理关系 ${String(row['relation_no'])} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changePartnerAgentStatus(
      { relation_no: String(row['relation_no'] ?? ''), status: target },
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
  <section class="panel">
    <header class="panel__header">
      <h2 class="panel__title">代理</h2>
      <button
        v-if="props.canCreate"
        type="button"
        class="primary-button"
        @click="showCreate = !showCreate"
      >
        新增代理
      </button>
    </header>

    <PayModal
      :open="showCreate"
      title="新增代理"
      width="md"
      @close="showCreate = false"
    >
      <form class="create-form" @submit.prevent="create">
      <label class="field"><span>上级编号</span><input v-model="form.parent_no" /></label>
      <label class="field"><span>下级编号</span><input v-model="form.child_no" /></label>
      <label class="field"
        ><span>层级</span><input v-model="form.level" inputmode="numeric"
      /></label>
      <label class="field"><span>路径</span><input v-model="form.path" /></label>
      <button type="submit" class="primary-button" :disabled="saving">提交</button>
    </form>
    </PayModal>

    <p v-if="actionError" class="error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="relation_no"
      :state="listStatus"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无代理关系"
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
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="props.canStatus" type="button" class="link-button" @click="toggle(record)">
          {{ String(record.status) === 'ACTIVE' ? '停用' : '启用' }}
        </button>
      </template>
    </PayDataTable>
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
  margin-bottom: 12px;
}

.panel__title {
  margin: 0;
  font-size: 16px;
}

.create-form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  margin-bottom: 12px;
}

.field input {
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

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
