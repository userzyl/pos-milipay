<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, statusLabel } from '@pos-web/shared'
import {
  PayDataTable,
  PayQueryForm,
  PayStatusTag,
  type PayTableColumn,
  PayModal
} from '@pos-web/ui'
import {
  changeMchStaffRole,
  changeMchStaffStatus,
  createMchStaff,
  fetchMchStaff,
  type MchStaffRow
} from '@/api/mch'
import { session } from '@/stores/instance'
import MchStaffCreateForm from './MchStaffCreateForm.vue'

/** P-MC-10 员工账号；新增不发密码明文，角色仅合法 roleCode。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('mch.staff.read')
const canCreate = auth.can('mch.staff.create') && !readonly
const canStatus = auth.can('mch.staff.status') && !readonly
const canRole = auth.can('mch.staff.role') && !readonly

// 当前只有 MCH_ADMIN 角色模板；无商户角色列表接口，故不提供自造角色。
const ROLE_OPTIONS = ['MCH_ADMIN']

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
} = usePagedList<MchStaffRow>(fetchMchStaff)

const showCreate = ref(false)
const saving = ref(false)
const actionError = ref('')
const roleDraft = reactive<Record<string, string>>({})

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'userNo', title: '账号', dataIndex: 'userNo', width: 150 },
  { key: 'loginName', title: '登录名', dataIndex: 'loginName', width: 160 },
  { key: 'roles', title: '角色', dataIndex: 'roles', width: 160 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'createdAt', title: '创建时间', dataIndex: 'createdAt', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 240 }
]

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

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function create(payload: { login_name: string; role_code: string }): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await createMchStaff(payload, createIdempotencyKey())
    showCreate.value = false
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: Record<string, unknown>): Promise<void> {
  const target = String(row['status']) === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  if (!window.confirm(`确认将员工 ${String(row['loginName'])} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changeMchStaffStatus(
      { user_no: String(row['userNo'] ?? ''), status: target },
      createIdempotencyKey()
    )
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

async function changeRole(row: Record<string, unknown>): Promise<void> {
  const userNo = String(row['userNo'] ?? '')
  const role = roleDraft[userNo] ?? ''
  if (!role) {
    actionError.value = '请选择角色'
    return
  }
  actionError.value = ''
  try {
    await changeMchStaffRole({ user_no: userNo, role_code: role }, createIdempotencyKey())
    roleDraft[userNo] = ''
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
        <h1 class="page__title">员工账号</h1>
        <p class="page__hint">新增员工不发送密码明文；角色仅能选择已存在的合法 roleCode。</p>
      </div>
      <button
        v-if="canCreate"
        type="button"
        class="primary-button"
        @click="showCreate = !showCreate"
      >
        {{ showCreate ? '收起' : '新增员工' }}
      </button>
    </header>

    <PayModal
      :open="showCreate"
      title="新增员工"
      width="md"
      @close="showCreate = false"
    >
      <MchStaffCreateForm
        :saving="saving"
        @submit="create"
        @cancel="showCreate = false"
      />
    </PayModal>

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>关键字</span>
        <input v-model="filters.keyword" placeholder="登录名" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="ACTIVE">正常</option>
          <option value="DISABLED">停用</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="rows"
      row-key="userNo"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无员工"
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
        <span v-else-if="column.key === 'createdAt'">
          {{ formatDateTime(String(record.createdAt ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <template v-if="canRole">
          <select v-model="roleDraft[String(record.userNo ?? '')]" class="role-select">
            <option value="">角色</option>
            <option v-for="item in ROLE_OPTIONS" :key="item" :value="item">{{ statusLabel('roleCode', item) }}</option>
          </select>
          <button type="button" class="link-button" @click="changeRole(record)">改角色</button>
        </template>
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

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.field input,
.field select {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.role-select {
  height: 28px;
  padding: 0 6px;
  margin-right: 6px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}
</style>
