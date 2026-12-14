<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayDataTable, PayDrawer } from '@pos-web/ui'
import {
  createRole,
  disableRole,
  enableRole,
  fetchPublishedPermissions,
  fetchRoleRows,
  fetchRoleVersions,
  roleEditable,
  updateRole,
  type RoleRow,
  type RoleVersionRow
} from '@/api/approval-execute'
import {
  fetchMenuTree,
  fetchRoleMenuCodes,
  saveRoleMenuCodes,
  type MenuNode
} from '@/api/menu-config'
import { fetchRoleDataScope, saveRoleDataScope } from '@/api/org'
import { session } from '@/stores/instance'
import RoleRowOps from './roles/RoleRowOps.vue'
import { ROLE_COLUMNS, SCOPE_LABEL, roleEmptyText } from './roles/role-columns'

/**
 * P-OP-11 角色面板：§3.9 租户自建角色写操作。
 *
 * 四条边界在页面上明示：只从平台白名单勾选、必须是管理员角色子集、不含平台专属码、
 * 不可删除只停用；停用前必须迁移持有账号（后端 count 校验，页面展示原因）。
 */
const auth = session().auth
const canPage = auth.can('gov.role.read')
const canCreate = auth.can('gov.role.create')
const canEdit = auth.can('gov.role.edit')
const canDisable = auth.can('gov.role.disable')
const canVersion = auth.can('gov.role.version')
const canMenuRead = auth.can('sys.menu.read')
const canMenuRoleRead = auth.can('sys.menu.roleread')
const canGrant = auth.can('sys.menu.grant') && auth.readonly !== true
const canScopeRead = auth.can('sys.role.datascoperead')
const canScopeWrite = auth.can('sys.role.datascope') && auth.readonly !== true

const rows = ref<readonly RoleRow[]>([])
const loading = ref(true)
const listError = ref('')
const actionError = ref('')
const whitelist = ref<readonly string[]>([])
const versions = ref<readonly RoleVersionRow[]>([])
const showForm = ref(false)
const editing = ref<RoleRow | null>(null)
const form = reactive({ role_code: '', role_name: '', remark: '', perm_codes: [] as string[] })

const tenantId = ref(auth.identity?.tenantId ?? '0')
const authOpen = ref(false)
const authRole = ref<RoleRow | null>(null)
const authMenuTree = ref<readonly MenuNode[]>([])
const authMenuAll = ref<readonly string[]>([])
const authChecked = ref<string[]>([])
const authScope = ref('')
const authBusy = ref(false)
const authLoading = ref(false)
const authError = ref('')
const authNotice = ref('')

const SCOPE_OPTIONS = ['PLATFORM', 'SERVICE_PROVIDER', 'MERCHANT', 'DIRECT_MERCHANT', 'SELF', 'DEPT']

interface FlatMenu {
  readonly node: MenuNode
  readonly depth: number
}
function flattenMenu(nodes: readonly MenuNode[], depth = 0, out: FlatMenu[] = []): FlatMenu[] {
  for (const node of nodes) {
    out.push({ node, depth })
    flattenMenu(node.children, depth + 1, out)
  }
  return out
}
const authMenus = computed(() => flattenMenu(authMenuTree.value))
const authMenuCodes = computed(() => new Set(authMenus.value.map((item) => item.node.menu_code)))

const builtinCount = computed(() => rows.value.filter((row) => row.builtin).length)
const emptyText = computed(() => roleEmptyText(builtinCount.value))

async function load(): Promise<void> {
  loading.value = true
  listError.value = ''
  try {
    rows.value = [...(await fetchRoleRows())]
    if (canCreate || canEdit) whitelist.value = [...(await fetchPublishedPermissions())]
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  form.role_code = ''
  form.role_name = ''
  form.remark = ''
  form.perm_codes = []
  actionError.value = ''
  showForm.value = true
}

function openEdit(row: RoleRow): void {
  const editable = roleEditable(row)
  if (!editable.editable) {
    actionError.value = editable.reason
    return
  }
  editing.value = row
  form.role_code = row.role_code
  form.role_name = row.role_name
  form.remark = ''
  form.perm_codes = []
  actionError.value = ''
  showForm.value = true
}

async function submit(): Promise<void> {
  actionError.value = ''
  if (!form.role_code.trim() || !form.role_name.trim() || form.perm_codes.length === 0) {
    actionError.value = '角色编码、名称与至少一个权限点必填'
    return
  }
  try {
    const payload = {
      role_code: form.role_code.trim(),
      role_name: form.role_name.trim(),
      remark: form.remark.trim() || undefined,
      perm_codes: form.perm_codes
    }
    if (editing.value) {
      await updateRole(payload, `role-update-${Date.now()}`)
    } else {
      await createRole(payload, `role-create-${Date.now()}`)
    }
    showForm.value = false
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function toggleStatus(row: RoleRow): Promise<void> {
  actionError.value = ''
  try {
    if (row.status === 'ACTIVE') {
      await disableRole(row.role_code, `role-disable-${Date.now()}`)
    } else {
      await enableRole(row.role_code, `role-enable-${Date.now()}`)
    }
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function loadVersions(row: RoleRow): Promise<void> {
  actionError.value = ''
  try {
    versions.value = [...(await fetchRoleVersions(row.role_code))]
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function openAuth(row: RoleRow): Promise<void> {
  authRole.value = row
  authOpen.value = true
  authError.value = ''
  authNotice.value = ''
  authLoading.value = true
  authMenuTree.value = []
  authMenuAll.value = []
  authChecked.value = []
  authScope.value = ''
  try {
    if (canMenuRead) {
      authMenuTree.value = await fetchMenuTree('op')
    }
    if (canMenuRoleRead) {
      const codes = await fetchRoleMenuCodes(row.role_code, tenantId.value.trim() || '0')
      authMenuAll.value = codes
      authChecked.value = codes.filter((code) => authMenuCodes.value.has(code))
    }
    if (canScopeRead) {
      const scope = await fetchRoleDataScope(tenantId.value.trim() || '0', row.role_code)
      authScope.value = scope.scope_type ?? ''
    }
  } catch (caught) {
    authError.value = describeRequestError(caught)
  } finally {
    authLoading.value = false
  }
}

/** 勾选联动：勾子带父，取消父清子；与服务端"完整 menu_codes"口径一致。 */
function toggleAuthMenu(code: string): void {
  const parentOf = new Map<string, string | null>()
  const childrenOf = new Map<string, string[]>()
  for (const item of authMenus.value) {
    parentOf.set(item.node.menu_code, item.node.parent_code ?? null)
    const list = childrenOf.get(item.node.menu_code) ?? []
    for (const child of item.node.children) list.push(child.menu_code)
    childrenOf.set(item.node.menu_code, list)
  }
  const next = new Set(authChecked.value)
  if (next.has(code)) {
    next.delete(code)
    const stack = [...(childrenOf.get(code) ?? [])]
    while (stack.length > 0) {
      const child = stack.pop()
      if (!child) continue
      next.delete(child)
      stack.push(...(childrenOf.get(child) ?? []))
    }
  } else {
    next.add(code)
    let cursor = parentOf.get(code) ?? null
    while (cursor) {
      next.add(cursor)
      cursor = parentOf.get(cursor) ?? null
    }
  }
  authChecked.value = [...next]
}

/** 半选：父节点自身未勾、但有后代被勾。原生 checkbox 的 indeterminate 只接受属性绑定。 */
function isPartial(code: string): boolean {
  if (authChecked.value.includes(code)) return false
  const node = authMenus.value.find((item) => item.node.menu_code === code)?.node
  if (!node) return false
  const stack = [...node.children]
  while (stack.length > 0) {
    const child = stack.pop()
    if (!child) continue
    if (authChecked.value.includes(child.menu_code)) return true
    stack.push(...child.children)
  }
  return false
}

async function saveAuth(): Promise<void> {
  if (!authRole.value) return
  authBusy.value = true
  authError.value = ''
  authNotice.value = ''
  try {
    if (canGrant) {
      const otherEnds = authMenuAll.value.filter((code) => !authMenuCodes.value.has(code))
      const merged = [...otherEnds, ...authChecked.value]
      await saveRoleMenuCodes(
        authRole.value.role_code,
        merged,
        createIdempotencyKey(),
        tenantId.value.trim() || '0'
      )
      authMenuAll.value = merged
    }
    if (canScopeWrite && authScope.value) {
      await saveRoleDataScope(
        tenantId.value.trim() || '0',
        authRole.value.role_code,
        authScope.value,
        createIdempotencyKey()
      )
    }
    authNotice.value = '授权已保存；已登录会话在下一次令牌刷新时生效（降权/停用立即生效）'
  } catch (caught) {
    authError.value = describeRequestError(caught)
  } finally {
    authBusy.value = false
  }
}

onMounted(() => {
  if (canPage) void load()
})
</script>

<template>
  <section class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">角色</h2>
        <p class="panel__hint">
          租户自建角色只能从平台已发布权限点勾选，且必须是<strong>管理员角色子集</strong>，
          不得包含渠道配置、成本、路由、密钥重置等平台专属权限；<strong>不可删除，只能停用</strong>。
        </p>
      </div>
      <button v-if="canCreate" type="button" class="panel__btn" @click="openCreate">
        新建角色
      </button>
    </header>

    <p v-if="actionError" class="warn" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="ROLE_COLUMNS"
      :rows="rows"
      row-key="role_code"
      :state="!canPage ? 'forbidden' : listError ? 'error' : 'ready'"
      :loading="loading"
      :error-text="listError"
      :empty-scene="builtinCount > 0 ? 'noData' : 'firstUse'"
      :empty-text="emptyText"
      :total="rows.length"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'role_code'" class="cell-code">{{ record.role_code }}</span>
        <span
          v-else-if="column.key === 'kind'"
          :class="record.builtin ? 'tag-builtin' : 'tag-custom'"
        >
          {{ record.builtin ? '内置' : '自定义' }}
        </span>
        <span v-else-if="column.key === 'data_scope'" class="cell-scope">
          {{ SCOPE_LABEL[String(record.data_scope ?? '')] ?? record.data_scope }}
        </span>
        <span v-else-if="column.key === 'permission_count'" class="cell-num">
          {{ record.permission_count }} 项
        </span>
        <span v-else-if="column.key === 'account_count'" class="cell-num">
          {{ record.account_count }} 个
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button
          v-if="canEdit && !record.builtin"
          type="button"
          class="link"
          @click="openEdit(record as unknown as RoleRow)"
        >
          编辑
        </button>
        <button
          v-if="canDisable && !record.builtin"
          type="button"
          class="link"
          @click="toggleStatus(record as unknown as RoleRow)"
        >
          {{ record.status === 'ACTIVE' ? '停用' : '启用' }}
        </button>
        <button
          v-if="canVersion && !record.builtin"
          type="button"
          class="link"
          @click="loadVersions(record as unknown as RoleRow)"
        >
          版本
        </button>
        <button
          v-if="canMenuRoleRead || canScopeRead"
          type="button"
          class="link"
          @click="openAuth(record as unknown as RoleRow)"
        >
          菜单与数据范围
        </button>
        <RoleRowOps :record="record as unknown as RoleRow" />
      </template>
    </PayDataTable>

    <section v-if="versions.length > 0" class="versions">
      <h3>版本历史</h3>
      <ul>
        <li v-for="item in versions" :key="item.version_no">
          v{{ item.version_no }} · 改动人 {{ item.operator }} · 影响 {{ item.affected_accounts }} 个账号 ·
          改后 {{ item.after.length }} 项
        </li>
      </ul>
    </section>

    <PayDrawer
      :open="authOpen"
      :title="authRole ? `角色授权 ${authRole.role_code}` : '角色授权'"
      subtitle="菜单/按钮授权必须是你权限的子集；数据范围只能收窄不能放宽"
      width="lg"
      @close="authOpen = false"
    >
      <p v-if="authLoading" class="hint">正在加载授权…</p>
      <p v-if="authError" class="warn" role="alert">{{ authError }}</p>
      <p v-if="authNotice" class="notice" role="status">{{ authNotice }}</p>

      <section v-if="canScopeRead" class="scope-block">
        <label class="scope-field">
          角色数据范围
          <select v-model="authScope" :disabled="!canScopeWrite">
            <option value="">（未设置）</option>
            <option v-for="scope in SCOPE_OPTIONS" :key="scope" :value="scope">
              {{ SCOPE_LABEL[scope] ?? scope }}
            </option>
          </select>
        </label>
        <p class="hint">角色数据范围是账号数据域的上界；账号只能在其内收窄。</p>
      </section>

      <section v-if="canMenuRead" class="menu-block">
        <h4 class="menu-block__title">菜单与按钮授权</h4>
        <div class="menu-list">
          <label v-for="item in authMenus" :key="item.node.menu_code" class="menu-row">
            <input
              type="checkbox"
              :checked="authChecked.includes(item.node.menu_code)"
              :indeterminate="isPartial(item.node.menu_code)"
              :disabled="!canGrant || item.node.status !== 'ACTIVE'"
              @change="toggleAuthMenu(item.node.menu_code)"
            />
            <span :style="{ paddingLeft: `${item.depth * 14}px` }">
              {{ item.node.title }}
              <span class="menu-code">{{ item.node.menu_code }}</span>
              <span class="tag">{{ item.node.menu_type }}</span>
              <span v-if="item.node.permission_code" class="menu-code">
                {{ item.node.permission_code }}
              </span>
            </span>
          </label>
          <p v-if="authMenus.length === 0" class="hint">平台模板没有该端菜单；请先在「菜单配置」建立。</p>
        </div>
        <p v-if="!canGrant" class="hint">当前账号无菜单授权写权限（sys.menu.grant），仅可查看。</p>
      </section>

      <template #footer>
        <button
          type="button"
          class="panel__btn"
          :disabled="authBusy || (!canGrant && !canScopeWrite)"
          @click="saveAuth"
        >
          {{ authBusy ? '保存中…' : '保存授权' }}
        </button>
        <button type="button" class="link" @click="authOpen = false">关闭</button>
      </template>
    </PayDrawer>

    <Teleport to="body">
      <div v-if="showForm" class="modal" role="dialog" aria-modal="true">
        <div class="modal__panel">
          <h3>{{ editing ? '编辑角色' : '新建角色' }}</h3>
          <label>角色编码<input v-model="form.role_code" :disabled="!!editing" /></label>
          <label>角色名称<input v-model="form.role_name" /></label>
          <label>用途说明<input v-model="form.remark" /></label>
          <fieldset>
            <legend>权限点（平台白名单）</legend>
            <label v-for="code in whitelist" :key="code" class="check">
              <input v-model="form.perm_codes" type="checkbox" :value="code" />
              {{ code }}
            </label>
          </fieldset>
          <div class="modal__actions">
            <button type="button" class="panel__btn" @click="submit">保存</button>
            <button type="button" class="link" @click="showForm = false">取消</button>
          </div>
        </div>
      </div>
    </Teleport>
  </section>
</template>

<style scoped>
.panel {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--radius-md);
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
  font-weight: 600;
  font-size: var(--text-section);
}

.panel__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.panel__btn {
  height: 32px;
  padding: 0 12px;
  color: #fff;
  background: var(--accent);
  border: 0;
  border-radius: 8px;
  cursor: pointer;
}

.warn {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--warn);
  font-size: var(--text-body);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.link {
  margin-right: 8px;
  color: var(--accent);
  background: none;
  border: 0;
  cursor: pointer;
}

.cell-code,
.cell-scope,
.cell-num {
  color: var(--ink-2);
  font-variant-numeric: tabular-nums;
}

.tag-builtin,
.tag-custom {
  display: inline-block;
  padding: 0 8px;
  font-size: var(--text-label);
  line-height: 22px;
  border-radius: var(--radius-pill);
}

.tag-builtin {
  color: var(--ink-3);
  background: var(--panel-3);
}

.tag-custom {
  color: var(--accent);
  background: var(--accent-soft);
}

.versions ul {
  padding-left: 18px;
  color: var(--ink-2);
  font-size: 12px;
}

.hint {
  margin: 0 0 8px;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.notice {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--info);
  font-size: var(--text-body);
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  border-radius: var(--radius-sm);
}

.scope-block,
.menu-block {
  padding: 12px;
  margin-bottom: 12px;
  background: var(--glass);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.scope-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-width: 320px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.scope-field select {
  height: 32px;
  padding: 0 8px;
  color: var(--ink-1);
  background: var(--glass-strong);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.menu-block__title {
  margin: 0 0 8px;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.menu-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 360px;
  overflow: auto;
}

.menu-row {
  display: flex;
  gap: 6px;
  align-items: center;
  color: var(--ink-2);
  font-size: var(--text-label);
}

.menu-code {
  color: var(--ink-4);
  font-family: var(--font-mono);
  font-size: var(--text-label-sm);
}

.modal {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  place-items: center;
  background: rgb(6 17 31 / 55%);
}

.modal__panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: min(520px, 92vw);
  max-height: 80vh;
  padding: 20px;
  overflow: auto;
  background: var(--bg);
  border-radius: 12px;
}

.modal__panel label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}

.modal__panel label.check {
  flex-direction: row;
  align-items: center;
  gap: 6px;
}

.modal__panel input {
  height: 32px;
  padding: 0 8px;
  font: inherit;
  border: 1px solid var(--border-strong);
  border-radius: 8px;
}

.modal__actions {
  display: flex;
  gap: 12px;
  align-items: center;
}
</style>
