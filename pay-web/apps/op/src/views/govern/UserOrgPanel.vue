<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, formatDate } from '@pos-web/shared'
import { PayDrawer } from '@pos-web/ui'
import { fetchManagedRoles, type ManagedRole } from '@/api/menu-config'
import {
  assignOrgUserPosts,
  assignOrgUserRoles,
  createOrgUser,
  fetchDeptTree,
  fetchOrgUsers,
  fetchPosts,
  resetOrgUserPassword,
  setOrgUserDataScope,
  setOrgUserStatus,
  updateOrgUser,
  type DeptNode,
  type OrgUserDraft,
  type OrgUserEditDraft,
  type OrgUserRow,
  type PostRow
} from '@/api/org'
import { session } from '@/stores/instance'

/**
 * 人员管理（§3.11 账号体系、§5.6.3 子账号、§18.1 页面结构）。
 *
 * 与「账号」页签的分工：账号页管登录安全（锁定/交接/MFA），本页管组织归属
 * （部门/岗位/角色/数据域）。停用仍走账号生命周期，交接未完成会被拒绝。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('sys.user.read')
const canCreate = auth.can('sys.user.create') && !readonly
const canEdit = auth.can('sys.user.edit') && !readonly
const canStatus = auth.can('sys.user.status') && !readonly
const canReset = auth.can('sys.user.resetpwd') && !readonly
const canAssignRole = auth.can('sys.user.assignrole') && !readonly
const canAssignPost = auth.can('sys.user.assignpost') && !readonly
const canDataScope = auth.can('sys.user.datascope') && !readonly
const canRoleRead = auth.can('gov.role.read')
const canPostRead = auth.can('sys.post.read')

const tenantId = ref(auth.identity?.tenantId ?? '0')
const deptTree = ref<readonly DeptNode[]>([])
const selectedDept = ref<number | null>(null)
const posts = ref<readonly PostRow[]>([])
const roles = ref<readonly ManagedRole[]>([])

const rows = ref<readonly OrgUserRow[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')

const filters = reactive({ keyword: '', post_id: '', status: '' })
const selected = ref<Set<string>>(new Set())

const drawerOpen = ref(false)
const editing = ref<OrgUserRow | null>(null)
const busy = ref(false)
const form = reactive({
  login_name: '',
  real_name: '',
  mobile: '',
  dept_id: null as number | null,
  post_ids: [] as number[],
  role_codes: [] as string[],
  data_scope: 'PLATFORM'
})

const SCOPE_LABEL: Readonly<Record<string, string>> = {
  PLATFORM: '平台',
  SERVICE_PROVIDER: '服务商',
  MERCHANT: '商户',
  DIRECT_MERCHANT: '直连商户',
  SELF: '仅本人',
  DEPT: '本部门'
}
const SCOPE_OPTIONS = ['PLATFORM', 'SERVICE_PROVIDER', 'MERCHANT', 'DIRECT_MERCHANT', 'SELF', 'DEPT']

interface FlatDept {
  readonly node: DeptNode
  readonly depth: number
}
function flatten(nodes: readonly DeptNode[], depth = 0, out: FlatDept[] = []): FlatDept[] {
  for (const node of nodes) {
    out.push({ node, depth })
    flatten(node.children, depth + 1, out)
  }
  return out
}
const flatDepts = computed(() => flatten(deptTree.value))
const selectedDeptName = computed(
  () => flatDepts.value.find((item) => item.node.id === selectedDept.value)?.node.name ?? '全部部门'
)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const pageRows = computed(() => rows.value)
const emptyText = computed(() =>
  canCreate
    ? '当前筛选下没有人员。可切换部门或清除筛选，或点「新建人员」建号。'
    : '当前筛选下没有人员；当前账号没有建号权限。'
)

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  listError.value = ''
  try {
    const result = await fetchOrgUsers(tenantId.value.trim(), {
      dept_id: selectedDept.value ?? undefined,
      post_id: filters.post_id || undefined,
      status: filters.status || undefined,
      keyword: filters.keyword.trim() || undefined,
      page: page.value,
      page_size: pageSize.value
    })
    rows.value = result.list
    total.value = result.total
    selected.value = new Set()
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function loadMeta(): Promise<void> {
  try {
    deptTree.value = await fetchDeptTree(tenantId.value.trim())
  } catch (caught) {
    listError.value = describeRequestError(caught)
  }
  if (canPostRead) {
    try {
      posts.value = await fetchPosts(tenantId.value.trim())
    } catch {
      posts.value = []
    }
  }
  if (canRoleRead) {
    try {
      roles.value = await fetchManagedRoles(tenantId.value.trim())
    } catch {
      roles.value = []
    }
  }
}

function selectDept(id: number | null): void {
  selectedDept.value = id
  page.value = 1
  void load()
}

function toggleRow(userNo: string): void {
  const next = new Set(selected.value)
  if (next.has(userNo)) next.delete(userNo)
  else next.add(userNo)
  selected.value = next
}

function toggleAll(): void {
  selected.value =
    selected.value.size === rows.value.length
      ? new Set()
      : new Set(rows.value.map((row) => row.user_no))
}

function openCreate(): void {
  editing.value = null
  form.login_name = ''
  form.real_name = ''
  form.mobile = ''
  form.dept_id = selectedDept.value
  form.post_ids = []
  form.role_codes = []
  form.data_scope = auth.dataScope ?? 'PLATFORM'
  actionError.value = ''
  notice.value = ''
  drawerOpen.value = true
}

function openEdit(row: OrgUserRow): void {
  editing.value = row
  form.login_name = row.login_name
  form.real_name = row.real_name ?? ''
  form.mobile = ''
  form.dept_id = row.dept_id
  form.post_ids = matchPostIds(row.post_codes)
  form.role_codes = matchRoleCodes(row.role_codes)
  form.data_scope = row.data_scope
  actionError.value = ''
  notice.value = ''
  drawerOpen.value = true
}

function matchPostIds(codes: string | null): number[] {
  if (!codes) return []
  const set = new Set(codes.split(',').map((item) => item.trim()))
  return posts.value.filter((post) => set.has(post.post_code)).map((post) => post.id)
}

function matchRoleCodes(codes: string | null): string[] {
  return codes
    ? codes.split(',').map((item) => item.trim()).filter((item) => item !== '')
    : []
}

async function submit(): Promise<void> {
  actionError.value = ''
  notice.value = ''
  if (editing.value) {
    if (!form.real_name.trim()) {
      actionError.value = '姓名必填'
      return
    }
  } else if (!form.login_name.trim()) {
    actionError.value = '登录名必填'
    return
  }
  busy.value = true
  try {
    if (editing.value) {
      const userNo = editing.value.user_no
      const edit: OrgUserEditDraft = {
        real_name: form.real_name,
        dept_id: form.dept_id,
        data_scope: form.data_scope
      }
      await updateOrgUser(userNo, edit, tenantId.value.trim(), createIdempotencyKey())
      if (canAssignRole) {
        await assignOrgUserRoles(userNo, form.role_codes, tenantId.value.trim(), createIdempotencyKey())
      }
      if (canAssignPost) {
        await assignOrgUserPosts(userNo, form.post_ids, tenantId.value.trim(), createIdempotencyKey())
      }
      if (canDataScope) {
        await setOrgUserDataScope(userNo, form.data_scope, tenantId.value.trim(), createIdempotencyKey())
      }
      notice.value = `已保存人员「${form.real_name.trim()}」`
    } else {
      const draft: OrgUserDraft = {
        login_name: form.login_name,
        real_name: form.real_name,
        mobile: form.mobile,
        dept_id: form.dept_id,
        post_ids: form.post_ids,
        role_codes: form.role_codes,
        data_scope: form.data_scope
      }
      await createOrgUser(draft, tenantId.value.trim(), createIdempotencyKey())
      notice.value = `已创建账号「${form.login_name.trim()}」；初始密码通过安全通道下发，首次登录强制改密`
    }
    drawerOpen.value = false
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

async function toggleStatus(row: OrgUserRow): Promise<void> {
  const target = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const verb = target === 'DISABLED' ? '停用' : '启用'
  const reason = window.prompt(`请输入${verb}「${row.login_name}」的原因（必填）`, '')
  if (reason === null) return
  if (!reason.trim()) {
    actionError.value = '原因必填'
    return
  }
  if (!window.confirm(`确认${verb}账号「${row.login_name}」？停用会立即踢下线。`)) return
  actionError.value = ''
  try {
    await setOrgUserStatus([row.user_no], target, reason.trim(), tenantId.value.trim(), createIdempotencyKey())
    notice.value = `已${verb}账号「${row.login_name}」`
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function batchDisable(): Promise<void> {
  if (selected.value.size === 0) return
  const reason = window.prompt(`批量停用 ${selected.value.size} 个账号的原因（必填）`, '')
  if (reason === null) return
  if (!reason.trim()) {
    actionError.value = '原因必填'
    return
  }
  if (!window.confirm(`确认批量停用 ${selected.value.size} 个账号？停用后立即踢下线，交接未完成的账号会被拒绝。`)) {
    return
  }
  actionError.value = ''
  try {
    await setOrgUserStatus(
      [...selected.value],
      'DISABLED',
      reason.trim(),
      tenantId.value.trim(),
      createIdempotencyKey()
    )
    notice.value = `已批量停用 ${selected.value.size} 个账号`
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function resetPassword(row: OrgUserRow): Promise<void> {
  const reason = window.prompt(`重置「${row.login_name}」密码的原因（必填）`, '')
  if (reason === null) return
  if (!reason.trim()) {
    actionError.value = '原因必填'
    return
  }
  if (!window.confirm(`确认重置「${row.login_name}」密码？重置后强制改密并踢下线。`)) return
  actionError.value = ''
  try {
    const result = await resetOrgUserPassword(
      row.user_no,
      reason.trim(),
      tenantId.value.trim(),
      createIdempotencyKey()
    )
    notice.value = result.delivered
      ? '新密码已通过安全通道一次性下发；系统不保存可查明文。请要求本人首次登录立即改密。'
      : '密码重置已提交；未确认下发成功，请联系本人核对。'
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

onMounted(() => {
  if (canRead) {
    void loadMeta()
    void load()
  }
})
</script>

<template>
  <section v-if="!canRead" class="panel">
    <p class="empty">当前账号没有人员读取权限（sys.user.read），入口不显示。</p>
  </section>

  <section v-else class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">人员管理</h2>
        <p class="panel__hint">
          本页管组织归属（部门 / 岗位 / 角色 / 数据域）；账号停用仍走生命周期，<strong>交接未完成会被拒绝</strong>。
          手机号只展示掩码，任何列表与日志都不出现完整号码。
        </p>
      </div>
      <div class="panel__actions">
        <label v-if="auth.dataScope === 'PLATFORM'" class="tenant">
          租户 ID
          <input v-model="tenantId" maxlength="32" @change="loadMeta(); load()" />
        </label>
        <button v-if="canStatus && selected.size > 0" type="button" class="btn-danger" @click="batchDisable">
          批量停用（{{ selected.size }}）
        </button>
        <button v-if="canCreate" type="button" class="btn-primary" @click="openCreate">新建人员</button>
      </div>
    </header>

    <div class="layout">
      <aside class="tree" aria-label="部门筛选">
        <button
          type="button"
          class="tree__item"
          :class="{ 'tree__item--active': selectedDept === null }"
          @click="selectDept(null)"
        >
          <span class="tree__label">全部部门</span>
        </button>
        <button
          v-for="item in flatDepts"
          :key="item.node.id"
          type="button"
          class="tree__item"
          :class="{ 'tree__item--active': selectedDept === item.node.id }"
          :style="{ paddingLeft: `${12 + item.depth * 18}px` }"
          @click="selectDept(item.node.id)"
        >
          <span class="tree__label">{{ item.node.name }}</span>
          <span class="tree__meta">{{ item.node.user_count }}</span>
        </button>
      </aside>

      <div class="main">
        <div class="filters">
          <label class="field">
            关键字
            <input v-model="filters.keyword" placeholder="登录名 / 姓名 / 手机号" @keyup.enter="load" />
          </label>
          <label class="field">
            岗位
            <select v-model="filters.post_id">
              <option value="">全部</option>
              <option v-for="post in posts" :key="post.id" :value="String(post.id)">{{ post.post_name }}</option>
            </select>
          </label>
          <label class="field">
            状态
            <select v-model="filters.status">
              <option value="">全部</option>
              <option value="ACTIVE">正常</option>
              <option value="DISABLED">停用</option>
              <option value="LOCKED">锁定</option>
            </select>
          </label>
          <button type="button" class="btn-ghost" @click="load">查询</button>
        </div>

        <p class="scope-line">
          当前筛选：{{ selectedDeptName }} · 共 {{ total }} 人
        </p>

        <p v-if="listError" class="err" role="alert">{{ listError }}</p>
        <p v-if="actionError" class="err" role="alert">{{ actionError }}</p>
        <p v-if="notice" class="info" role="status">{{ notice }}</p>

        <div class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th scope="col" class="check">
                  <input
                    type="checkbox"
                    :checked="selected.size > 0 && selected.size === rows.length"
                    aria-label="全选"
                    @change="toggleAll"
                  />
                </th>
                <th scope="col">账号</th>
                <th scope="col">姓名</th>
                <th scope="col">手机号</th>
                <th scope="col">部门</th>
                <th scope="col">岗位</th>
                <th scope="col">角色</th>
                <th scope="col">数据域</th>
                <th scope="col">状态</th>
                <th scope="col">最近登录</th>
                <th scope="col">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading">
                <td colspan="11" class="empty">正在加载人员…</td>
              </tr>
              <tr v-else-if="pageRows.length === 0">
                <td colspan="11" class="empty">{{ emptyText }}</td>
              </tr>
              <tr v-for="row in pageRows" v-else :key="row.user_no">
                <td class="check">
                  <input
                    type="checkbox"
                    :checked="selected.has(row.user_no)"
                    :aria-label="`选择 ${row.login_name}`"
                    @change="toggleRow(row.user_no)"
                  />
                </td>
                <td class="code">{{ row.login_name }}</td>
                <td>{{ row.real_name ?? '—' }}</td>
                <td class="code">{{ row.mobile_mask ?? '—' }}</td>
                <td>{{ row.dept_name ?? '—' }}</td>
                <td>{{ row.post_codes ?? '—' }}</td>
                <td>{{ row.role_codes ?? '—' }}</td>
                <td>{{ SCOPE_LABEL[row.data_scope] ?? row.data_scope }}</td>
                <td>
                  <span class="tag" :class="{ 'tag--off': row.status !== 'ACTIVE' }">
                    {{ row.status === 'ACTIVE' ? '正常' : row.status === 'LOCKED' ? '锁定' : '停用' }}
                  </span>
                </td>
                <td class="code">{{ row.last_login_at ? formatDate(row.last_login_at) : '—' }}</td>
                <td class="ops">
                  <button v-if="canEdit" type="button" class="link" @click="openEdit(row)">编辑</button>
                  <button v-if="canStatus" type="button" class="link" @click="toggleStatus(row)">
                    {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
                  </button>
                  <button v-if="canReset" type="button" class="link" @click="resetPassword(row)">
                    重置密码
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="pager">
          <button type="button" class="btn-ghost" :disabled="page <= 1" @click="page -= 1; load()">
            上一页
          </button>
          <span>{{ page }} / {{ totalPages }}</span>
          <button type="button" class="btn-ghost" :disabled="page >= totalPages" @click="page += 1; load()">
            下一页
          </button>
        </div>
      </div>
    </div>

    <PayDrawer
      :open="drawerOpen"
      :title="editing ? `编辑人员 ${editing.login_name}` : '新建人员'"
      width="lg"
      @close="drawerOpen = false"
    >
      <form class="form" @submit.prevent="submit">
        <label>登录名<input v-model="form.login_name" :disabled="!!editing" maxlength="64" /></label>
        <label>姓名<input v-model="form.real_name" maxlength="64" /></label>
        <label v-if="!editing">
          手机号
          <input v-model="form.mobile" maxlength="20" placeholder="仅用于哈希与掩码展示" />
        </label>
        <label>
          部门
          <select v-model="form.dept_id">
            <option :value="null">（未分配）</option>
            <option v-for="item in flatDepts" :key="item.node.id" :value="item.node.id">
              {{ '—'.repeat(item.depth) }} {{ item.node.name }}
            </option>
          </select>
        </label>
        <label>
          数据域
          <select v-model="form.data_scope" :disabled="editing ? !canDataScope : false">
            <option v-for="scope in SCOPE_OPTIONS" :key="scope" :value="scope">
              {{ SCOPE_LABEL[scope] }}
            </option>
          </select>
        </label>

        <fieldset v-if="canAssignRole" class="checks">
          <legend>角色（权限由角色承载）</legend>
          <label v-for="role in roles" :key="role.role_code" class="check">
            <input v-model="form.role_codes" type="checkbox" :value="role.role_code" />
            {{ role.role_name }}（{{ role.role_code }}）
          </label>
          <p v-if="roles.length === 0" class="hint">
            没有可分配角色：请确认本租户已有角色，且当前账号具备 gov.role.read。
          </p>
        </fieldset>

        <fieldset v-if="canAssignPost" class="checks">
          <legend>岗位（可多选）</legend>
          <label v-for="post in posts" :key="post.id" class="check">
            <input v-model="form.post_ids" type="checkbox" :value="post.id" />
            {{ post.post_name }}（{{ post.post_code }}）
          </label>
          <p v-if="posts.length === 0" class="hint">
            没有可分配岗位：请先在「岗位管理」创建岗位，或当前账号无岗位读取权限。
          </p>
        </fieldset>

        <p class="hint">
          新建人员时至少选择一个角色；初始密码通过安全通道下发，首次登录强制改密。
          数据域只能收窄不能放宽，后端会再次校验。
        </p>
      </form>
      <template #footer>
        <button type="button" class="btn-primary" :disabled="busy" @click="submit">
          {{ busy ? '保存中…' : '保存' }}
        </button>
        <button type="button" class="link" @click="drawerOpen = false">取消</button>
      </template>
    </PayDrawer>
  </section>
</template>

<style scoped>
.panel {
  padding: 16px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  backdrop-filter: blur(12px);
}

.panel__head {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.panel__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-size: var(--text-section);
  font-weight: 600;
}

.panel__hint,
.hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.panel__hint strong {
  color: var(--ink-2);
}

.panel__actions {
  display: flex;
  gap: 12px;
  align-items: flex-end;
}

.tenant,
.field,
.form label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: var(--text-label);
  color: var(--ink-3);
}

.tenant input,
.field input,
.field select,
.form input,
.form select {
  height: 32px;
  padding: 0 8px;
  font: inherit;
  color: var(--ink-1);
  background: var(--glass);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.layout {
  display: grid;
  grid-template-columns: minmax(220px, 0.7fr) minmax(0, 2fr);
  gap: 16px;
}

.tree {
  max-height: 640px;
  padding: 8px;
  overflow: auto;
  background: var(--glass);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.tree__item {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 100%;
  padding: 6px 12px;
  font: inherit;
  color: var(--ink-2);
  text-align: left;
  background: none;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.tree__item:hover,
.tree__item--active {
  color: var(--accent);
  background: var(--accent-soft);
}

.tree__label {
  flex: 1;
}

.tree__meta {
  color: var(--ink-4);
  font-size: var(--text-label-sm);
}

.main {
  min-width: 0;
}

.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  margin-bottom: var(--space-2);
}

.scope-line {
  margin: 0 0 var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
}

.btn-primary,
.btn-ghost,
.btn-danger {
  height: 32px;
  padding: 0 16px;
  font: inherit;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.btn-primary {
  color: var(--on-accent);
  background: var(--accent);
  border: 0;
}

.btn-ghost {
  color: var(--ink-2);
  background: var(--glass);
  border: 1px solid var(--border-strong);
}

.btn-danger {
  color: var(--on-accent);
  background: var(--down);
  border: 0;
}

.table-wrap {
  overflow: auto;
  background: var(--glass);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.table {
  width: 100%;
  min-width: 1080px;
  border-collapse: collapse;
  font-size: var(--text-body);
}

.table th,
.table td {
  padding: 9px 10px;
  text-align: left;
  border-bottom: 1px solid var(--border);
}

.table th {
  color: var(--ink-3);
  font-size: var(--text-label);
  font-weight: 600;
  background: var(--panel-2);
}

.table .check {
  width: 32px;
}

.code,
.num {
  color: var(--ink-2);
  font-family: var(--font-mono);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.ops {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.link {
  padding: 0;
  font: inherit;
  color: var(--accent);
  background: none;
  border: 0;
  cursor: pointer;
}

.tag {
  display: inline-block;
  padding: 0 8px;
  font-size: var(--text-label-sm);
  line-height: 20px;
  color: var(--ink-3);
  background: var(--panel-3);
  border-radius: var(--radius-pill);
}

.tag--off {
  color: var(--warn);
  background: var(--warn-soft);
}

.err,
.info {
  padding: 8px 12px;
  margin: 0 0 12px;
  font-size: var(--text-body);
  line-height: 1.7;
  border: 1px solid;
  border-radius: var(--radius-sm);
}

.err {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}

.info {
  color: var(--info);
  background: var(--info-soft);
  border-color: var(--info-border);
}

.empty {
  padding: 12px;
  color: var(--ink-3);
  font-size: var(--text-body);
}

.pager {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: flex-end;
  margin-top: var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label);
}

.form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.checks {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.checks legend {
  padding: 0 4px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.check {
  flex-direction: row !important;
  align-items: center;
  gap: 6px;
  font-size: var(--text-label);
}

@media (max-width: 1080px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
