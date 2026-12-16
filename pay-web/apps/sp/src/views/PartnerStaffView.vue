<script setup lang="ts">
import { statusLabel } from '@pos-web/shared'
import { onMounted, ref } from 'vue'
import { PayPageState, PayModal } from '@pos-web/ui'
import { session } from '@/stores/instance'
import {
  changePartnerStaffRole,
  changePartnerStaffStatus,
  createPartnerStaff,
  fetchPartnerRoles,
  fetchPartnerStaff,
  type PartnerRoleRow,
  type PartnerStaffRow
} from '@/api/partner-ext'

/**
 * P-SP-15 子账号与角色（§5.6.3）。
 * 数据域只取令牌；角色只能从平台白名单选择，平台专属码永不下放。
 */
const auth = session().auth
const canRead = auth.can('sp.staff.read')
const canWrite = auth.can('sp.staff.create')

const rows = ref<PartnerStaffRow[]>([])
const roles = ref<PartnerRoleRow[]>([])
const loading = ref(false)
const error = ref('')
const loginName = ref('')
const showCreate = ref(false)
const roleCode = ref('SP_OPERATOR')

function key(): string {
  return `sp-staff-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    const page = await fetchPartnerStaff({ page: 1, page_size: 200 })
    rows.value = page.list ?? []
    roles.value = await fetchPartnerRoles()
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '加载失败'
  } finally {
    loading.value = false
  }
}

async function create(): Promise<void> {
  if (!loginName.value.trim() || !roleCode.value) return
  await createPartnerStaff({ login_name: loginName.value.trim(), role_code: roleCode.value }, key())
  loginName.value = ''
  showCreate.value = false
  await load()
}

async function toggle(row: PartnerStaffRow): Promise<void> {
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  await changePartnerStaffStatus({ user_no: row.user_no, status: next }, key())
  await load()
}

async function changeRole(row: PartnerStaffRow): Promise<void> {
  const role = row.roles[0]
  if (!role) return
  await changePartnerStaffRole({ user_no: row.user_no, role_code: role }, key())
  await load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">子账号与角色</h1>
      <p class="page__hint">
        只能从平台已发布角色模板中选择；管理员角色是自建角色的上界，平台专属权限永不下放（§5.6.3）。
      </p>
    </header>

    <PayPageState v-if="!canRead" state="forbidden" description="当前账号没有查看子账号与角色的权限。" />
    <PayPageState v-else-if="loading" state="loading" />
    <PayPageState v-else-if="error" state="error" :description="error" @retry="load" />

    <template v-else>
      <button v-if="canWrite" type="button" class="primary-button" @click="showCreate = true">新增子账号</button>

      <PayModal
        :open="showCreate && canWrite"
        title="新建子账号"
        width="sm"
        @close="showCreate = false"
      >
        <form class="toolbar" @submit.prevent="create">
        <input v-model="loginName" placeholder="登录名" required />
        <select v-model="roleCode">
          <option v-for="role in roles" :key="role.role_code" :value="role.role_code">
            {{ role.role_name }}
          </option>
        </select>
        <button type="submit">新建子账号</button>
                <button type="button" @click="showCreate = false">取消</button>
        </form>
      </PayModal>

      <PayPageState v-if="rows.length === 0" state="empty" description="当前还没有子账号，可通过上方表单创建。" />
      <table v-else class="table">
        <thead>
          <tr><th>登录名</th><th>姓名</th><th>手机号</th><th>角色</th><th>状态</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.user_no">
            <td>{{ row.login_name }}</td>
            <td>{{ row.real_name ?? '—' }}</td>
            <td>{{ row.mobile_mask ?? '—' }}</td>
            <td>{{ row.roles.map((role) => statusLabel('roleCode', role)).join('、') || '—' }}</td>
            <td>{{ statusLabel('enableStatus', row.status) }}</td>
            <td>
              <button type="button" @click="toggle(row)">{{ row.status === 'ACTIVE' ? '停用' : '启用' }}</button>
              <button v-if="row.roles.length" type="button" @click="changeRole(row)">改角色</button>
            </td>
          </tr>
        </tbody>
      </table>
    </template>
  </section>
</template>

<style scoped>
.toolbar { display: flex; gap: 8px; margin-bottom: 14px; }
.toolbar input, .toolbar select { padding: 6px 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); }
.toolbar button, td button { padding: 4px 10px; cursor: pointer; }
.table { width: 100%; border-collapse: collapse; font-size: var(--text-body); }
.table th, .table td { padding: 8px 10px; text-align: left; border-bottom: 1px solid var(--border); }
.table th { color: var(--ink-3); font-weight: 500; }
</style>
