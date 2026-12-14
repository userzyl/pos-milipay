<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { session } from '@/stores/instance'
import {
  createMenu,
  fetchManagedRoles,
  fetchMenuTree,
  fetchRoleMenuCodes,
  saveRoleMenuCodes,
  setMenuStatus,
  sortMenus,
  updateMenu,
  type ManagedRole,
  type MenuDraft,
  type MenuEnd,
  type MenuNode,
  type MenuType
} from '@/api/menu-config'

/**
 * P-OP-11「菜单配置」页签（§3.9 / §3.11.4 / §15.3 / §18.1 / §18.2）。
 *
 * 三块能力：菜单定义（四端切换 + 树 + 编辑）、启停/排序、角色授权矩阵。
 * 权限只做减法：看不到的入口不渲染；后端拒绝（越权/互斥/跨租户）原样展示，
 * 不在前端猜测"应该可以通过"。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('sys.menu.read')
const canCreate = auth.can('sys.menu.create') && !readonly
const canEdit = auth.can('sys.menu.edit') && !readonly
const canStatus = auth.can('sys.menu.status') && !readonly
const canSort = auth.can('sys.menu.sort') && !readonly
const canRoleRead = auth.can('sys.menu.roleread') && auth.can('gov.role.read')
const canGrant = auth.can('sys.menu.grant') && !readonly

const ends: readonly { key: MenuEnd; label: string }[] = [
  { key: 'op', label: '平台运营' },
  { key: 'sp', label: '服务商' },
  { key: 'mch', label: '商户' },
  { key: 'dm', label: '直连商户' }
]

const end = ref<MenuEnd>('op')
const tree = ref<readonly MenuNode[]>([])
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')

const selectedCode = ref('')
const creating = ref(false)
const form = reactive({
  menu_code: '',
  parent_code: '',
  menu_type: 'MENU' as MenuType,
  title: '',
  path: '',
  component: '',
  icon: '',
  sort_no: 0,
  permission_code: '',
  visible: true,
  keep_alive: false,
  external_link: ''
})

const tenantId = ref(auth.identity?.tenantId ?? '0')
const roles = ref<readonly ManagedRole[]>([])
const roleError = ref('')
const roleLoading = ref(false)
const selectedRole = ref('')
const roleMenuAll = ref<readonly string[]>([])
const checkedCodes = ref<string[]>([])
const roleSaving = ref(false)

interface FlatMenu {
  readonly node: MenuNode
  readonly depth: number
}

function flatten(nodes: readonly MenuNode[], depth = 0, out: FlatMenu[] = []): FlatMenu[] {
  for (const node of nodes) {
    out.push({ node, depth })
    flatten(node.children, depth + 1, out)
  }
  return out
}

const flatMenus = computed(() => flatten(tree.value))
const selected = computed(() => flatMenus.value.find((item) => item.node.menu_code === selectedCode.value)?.node ?? null)
const endCodes = computed(() => new Set(flatMenus.value.map((item) => item.node.menu_code)))
const rolesWithGrants = computed(() => roles.value)
const emptyTreeText = computed(() =>
  canCreate
    ? `该端暂无菜单定义。可点「新建菜单」创建一级菜单，或先切换端确认。`
    : '该端暂无菜单定义；当前账号没有新建菜单的权限，请联系平台管理员。'
)
const emptyRoleText = computed(() =>
  canGrant
    ? '当前租户没有可分配的角色。租户 ID 为 0 表示平台模板角色；租户角色请填写对应租户 ID 后重新加载。'
    : '当前账号没有角色-菜单授权权限。'
)

async function loadTree(): Promise<void> {
  if (!canRead) return
  loading.value = true
  listError.value = ''
  try {
    tree.value = await fetchMenuTree(end.value)
    if (selectedCode.value && !flatMenus.value.some((item) => item.node.menu_code === selectedCode.value)) {
      selectedCode.value = ''
    }
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function switchEnd(next: MenuEnd): Promise<void> {
  if (end.value === next) return
  end.value = next
  selectedCode.value = ''
  creating.value = false
  tree.value = []
  await loadTree()
}

function selectNode(node: MenuNode): void {
  creating.value = false
  selectedCode.value = node.menu_code
  form.menu_code = node.menu_code
  form.parent_code = node.parent_code ?? ''
  form.menu_type = node.menu_type
  form.title = node.title
  form.path = node.path ?? ''
  form.component = node.component ?? ''
  form.icon = node.icon ?? ''
  form.sort_no = node.sort_no
  form.permission_code = node.permission_code ?? ''
  form.visible = node.visible
  form.keep_alive = node.keep_alive
  form.external_link = node.external_link ?? ''
  actionError.value = ''
  notice.value = ''
}

function startCreate(): void {
  creating.value = true
  selectedCode.value = ''
  form.menu_code = ''
  form.parent_code = ''
  form.menu_type = 'MENU'
  form.title = ''
  form.path = ''
  form.component = ''
  form.icon = ''
  form.sort_no = (flatMenus.value.at(-1)?.node.sort_no ?? 0) + 10
  form.permission_code = ''
  form.visible = true
  form.keep_alive = false
  form.external_link = ''
  actionError.value = ''
  notice.value = ''
}

function draft(): MenuDraft {
  return {
    menu_code: form.menu_code,
    parent_code: form.parent_code || null,
    menu_type: form.menu_type,
    title: form.title,
    path: form.path || null,
    component: form.component || null,
    icon: form.icon || null,
    sort_no: Number(form.sort_no) || 0,
    end: end.value,
    permission_code: form.permission_code || null,
    visible: form.visible,
    keep_alive: form.keep_alive,
    external_link: form.external_link || null
  }
}

async function submit(): Promise<void> {
  actionError.value = ''
  notice.value = ''
  if (!form.menu_code.trim() || !form.title.trim()) {
    actionError.value = '菜单编码与标题必填'
    return
  }
  if (form.menu_type === 'BUTTON' && !form.permission_code.trim()) {
    actionError.value = '按钮类型必须填写权限码'
    return
  }
  try {
    const saved = creating.value
      ? await createMenu(draft(), createIdempotencyKey())
      : await updateMenu(draft(), createIdempotencyKey())
    notice.value = creating.value ? `已新建菜单 ${saved.menu_code}` : `已保存菜单 ${saved.menu_code}`
    creating.value = false
    selectedCode.value = saved.menu_code
    await loadTree()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function toggleStatus(): Promise<void> {
  const node = selected.value
  if (!node) return
  const target = node.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const verb = target === 'DISABLED' ? '停用' : '启用'
  if (!window.confirm(`确认${verb}菜单「${node.title}」（${node.menu_code}）？停用后该入口从所有角色菜单中隐藏。`)) {
    return
  }
  actionError.value = ''
  try {
    await setMenuStatus(node.menu_code, target)
    notice.value = `已${verb}菜单 ${node.menu_code}`
    await loadTree()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function move(delta: number): Promise<void> {
  const node = selected.value
  if (!node) return
  const siblings = flatMenus.value
    .map((item) => item.node)
    .filter((item) => (item.parent_code ?? '') === (node.parent_code ?? ''))
  const index = siblings.findIndex((item) => item.menu_code === node.menu_code)
  const target = index + delta
  if (index < 0 || target < 0 || target >= siblings.length) return
  const reordered = [...siblings]
  const current = reordered[index]
  const other = reordered[target]
  if (!current || !other) return
  reordered[index] = other
  reordered[target] = current
  actionError.value = ''
  try {
    await sortMenus(reordered.map((item, order) => ({
      menu_code: item.menu_code,
      sort_no: (order + 1) * 10
    })))
    notice.value = '排序已保存'
    await loadTree()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function loadRoles(): Promise<void> {
  if (!canRoleRead) return
  roleLoading.value = true
  roleError.value = ''
  selectedRole.value = ''
  roleMenuAll.value = []
  checkedCodes.value = []
  try {
    roles.value = await fetchManagedRoles(tenantId.value.trim() || '0')
  } catch (caught) {
    roleError.value = describeRequestError(caught)
    roles.value = []
  } finally {
    roleLoading.value = false
  }
}

async function pickRole(roleCode: string): Promise<void> {
  selectedRole.value = roleCode
  roleError.value = ''
  actionError.value = ''
  try {
    const codes = await fetchRoleMenuCodes(roleCode, tenantId.value.trim() || '0')
    roleMenuAll.value = codes
    checkedCodes.value = codes.filter((code) => endCodes.value.has(code))
  } catch (caught) {
    roleError.value = describeRequestError(caught)
    roleMenuAll.value = []
    checkedCodes.value = []
  }
}

/**
 * 勾选联动（§18.1 角色菜单授权）：勾子节点自动带上祖先，取消父节点自动清空后代。
 * 不做"半选"状态存储——半选是 UI 推导，服务端仍以完整 menu_codes 为准。
 */
function toggleChecked(code: string): void {
  const parentOf = new Map<string, string | null>()
  const childrenOf = new Map<string, string[]>()
  for (const item of flatMenus.value) {
    const nodeCode = item.node.menu_code
    parentOf.set(nodeCode, item.node.parent_code ?? null)
    for (const child of item.node.children) {
      const list = childrenOf.get(nodeCode) ?? []
      list.push(child.menu_code)
      childrenOf.set(nodeCode, list)
    }
  }
  const next = new Set(checkedCodes.value)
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
  checkedCodes.value = [...next]
}

async function saveRoleMenus(): Promise<void> {
  if (!selectedRole.value) return
  const otherEnds = roleMenuAll.value.filter((code) => !endCodes.value.has(code))
  const merged = [...otherEnds, ...checkedCodes.value]
  if (!window.confirm(
    `确认把 ${selectedRole.value} 的「${ends.find((item) => item.key === end.value)?.label ?? end.value}」菜单授权更新为 ${checkedCodes.value.length} 项？`
  )) {
    return
  }
  roleSaving.value = true
  roleError.value = ''
  notice.value = ''
  try {
    const saved = await saveRoleMenuCodes(selectedRole.value, merged, createIdempotencyKey(),
      tenantId.value.trim() || '0')
    roleMenuAll.value = saved.menu_codes
    checkedCodes.value = saved.menu_codes.filter((code) => endCodes.value.has(code))
    notice.value = `已保存角色 ${saved.role_code} 的菜单授权`
  } catch (caught) {
    roleError.value = describeRequestError(caught)
  } finally {
    roleSaving.value = false
  }
}

onMounted(() => {
  if (canRead) {
    void loadTree()
    void loadRoles()
  }
})
</script>

<template>
  <section v-if="!canRead" class="panel">
    <p class="empty">当前账号没有菜单读取权限（gov.menu.read），入口不显示。</p>
  </section>

  <section v-else class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">菜单配置</h2>
        <p class="panel__hint">
          菜单定义仅平台模板可改；角色授权必须落在本租户，且所选菜单的权限码必须在你的权限子集内。
          菜单<strong>不可删除，只能停用</strong>（停用后从所有角色菜单中隐藏）。
        </p>
      </div>
      <button v-if="canCreate" type="button" class="btn" @click="startCreate">新建菜单</button>
    </header>

    <div class="ends" role="tablist" aria-label="端切换">
      <button
        v-for="item in ends"
        :key="item.key"
        type="button"
        class="ends__item"
        :class="{ 'ends__item--active': end === item.key }"
        role="tab"
        :aria-selected="end === item.key"
        @click="switchEnd(item.key)"
      >
        {{ item.label }}
      </button>
    </div>

    <p v-if="listError" class="warn" role="alert">{{ listError }}</p>
    <p v-if="actionError" class="warn" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>

    <div class="layout">
      <div class="tree" aria-label="菜单树">
        <p v-if="loading" class="hint">正在加载菜单…</p>
        <p v-else-if="flatMenus.length === 0" class="empty">{{ emptyTreeText }}</p>
        <button
          v-for="item in flatMenus"
          :key="item.node.menu_code"
          type="button"
          class="tree__item"
          :class="{ 'tree__item--active': selectedCode === item.node.menu_code, 'tree__item--off': item.node.status !== 'ACTIVE' }"
          :style="{ paddingLeft: `${12 + item.depth * 18}px` }"
          @click="selectNode(item.node)"
        >
          <span class="tree__label">{{ item.node.title }}</span>
          <span class="tree__code">{{ item.node.menu_code }}</span>
          <span class="tag">{{ item.node.menu_type }}</span>
          <span v-if="item.node.status !== 'ACTIVE'" class="tag tag--off">已停用</span>
          <span v-else-if="!item.node.visible" class="tag">隐藏</span>
        </button>
      </div>

      <div class="editor">
        <p v-if="!selected && !creating" class="empty">
          从左侧选择一个菜单查看详情；有新建权限时可点「新建菜单」。
        </p>
        <form v-else class="form" @submit.prevent="submit">
          <h3>{{ creating ? '新建菜单' : '编辑菜单' }}</h3>
          <label>
            菜单编码（创建后不可改）
            <input v-model="form.menu_code" :disabled="!creating" maxlength="64" />
          </label>
          <label>
            菜单类型
            <select v-model="form.menu_type">
              <option value="DIR">目录（只承载子菜单）</option>
              <option value="MENU">菜单（可路由页面）</option>
              <option value="BUTTON">按钮（必须填权限码）</option>
            </select>
          </label>
          <label>
            父菜单（空=一级）
            <select v-model="form.parent_code">
              <option value="">（一级菜单）</option>
              <option
                v-for="item in flatMenus"
                :key="item.node.menu_code"
                :value="item.node.menu_code"
                :disabled="item.node.menu_code === form.menu_code"
              >
                {{ '—'.repeat(item.depth) }} {{ item.node.title }}（{{ item.node.menu_code }}）
              </option>
            </select>
          </label>
          <label>标题<input v-model="form.title" maxlength="64" /></label>
          <label>路径<input v-model="form.path" placeholder="/admin/..." maxlength="128" /></label>
          <label>组件<input v-model="form.component" placeholder="govern/DeptPanel" maxlength="128" /></label>
          <label>外链<input v-model="form.external_link" placeholder="https://..." maxlength="512" /></label>
          <label>图标<input v-model="form.icon" maxlength="64" /></label>
          <label>排序<input v-model.number="form.sort_no" type="number" min="0" /></label>
          <label>
            权限码（{{ form.menu_type === 'BUTTON' ? '按钮必填' : '空=结构分组' }}）
            <input v-model="form.permission_code" maxlength="64" />
          </label>
          <label class="check">
            <input v-model="form.visible" type="checkbox" /> 在菜单中展示
          </label>
          <label class="check">
            <input v-model="form.keep_alive" type="checkbox" /> 页面缓存（keep-alive）
          </label>

          <div class="form__actions">
            <button v-if="creating ? canCreate : canEdit" type="submit" class="btn">保存</button>
            <button v-if="!creating && canStatus" type="button" class="btn btn--danger" @click="toggleStatus">
              {{ selected?.status === 'ACTIVE' ? '停用菜单' : '启用菜单' }}
            </button>
            <button v-if="canSort" type="button" class="link" @click="move(-1)">上移</button>
            <button v-if="canSort" type="button" class="link" @click="move(1)">下移</button>
            <button type="button" class="link" @click="creating = false; selectedCode = ''">取消</button>
          </div>
          <p v-if="!creating && selected?.builtin" class="hint">内置菜单可编辑展示字段与权限码，但不可删除。</p>
        </form>
      </div>
    </div>

    <section class="matrix">
      <header class="matrix__head">
        <div>
          <h3>角色授权矩阵</h3>
          <p class="hint">
            左侧选角色，右侧勾选该端菜单。保存时后端校验：菜单必须属于本租户/平台模板、
            权限码必须是授予者子集、不得命中互斥。
          </p>
        </div>
        <label class="tenant">
          租户 ID
          <input v-model="tenantId" maxlength="32" />
        </label>
        <button type="button" class="link" :disabled="roleLoading" @click="loadRoles">加载角色</button>
      </header>

      <p v-if="roleError" class="warn" role="alert">{{ roleError }}</p>
      <p v-if="roleLoading" class="hint">正在加载角色…</p>
      <p v-else-if="rolesWithGrants.length === 0" class="empty">{{ emptyRoleText }}</p>

      <div v-else class="matrix__body">
        <ul class="roles" aria-label="角色列表">
          <li v-for="role in rolesWithGrants" :key="role.role_code">
            <button
              type="button"
              class="roles__item"
              :class="{ 'roles__item--active': selectedRole === role.role_code }"
              @click="pickRole(role.role_code)"
            >
              <span>{{ role.role_name }}（{{ role.role_code }}）</span>
              <span class="roles__meta">
                {{ role.builtin ? '内置' : '自建' }} · 权限 {{ role.permission_count }} 项
              </span>
            </button>
          </li>
        </ul>

        <div class="checks">
          <p v-if="!selectedRole" class="empty">请选择左侧角色后勾选菜单。</p>
          <template v-else>
            <p class="hint">
              角色 {{ selectedRole }} · 当前端已勾选 {{ checkedCodes.length }} 项
              <span v-if="roleMenuAll.length > checkedCodes.length">
                （另有 {{ roleMenuAll.length - checkedCodes.length }} 项属于其他端，保存时保留）
              </span>
            </p>
            <label v-for="item in flatMenus" :key="item.node.menu_code" class="check-row">
              <input
                type="checkbox"
                :checked="checkedCodes.includes(item.node.menu_code)"
                :disabled="!canGrant || item.node.status !== 'ACTIVE'"
                @change="toggleChecked(item.node.menu_code)"
              />
              <span :style="{ paddingLeft: `${item.depth * 14}px` }">
                {{ item.node.title }}
                <span class="tree__code">{{ item.node.menu_code }}</span>
                <span class="tag">{{ item.node.menu_type }}</span>
                <span v-if="item.node.status !== 'ACTIVE'" class="tag tag--off">已停用</span>
              </span>
            </label>
            <button v-if="canGrant" type="button" class="btn" :disabled="roleSaving" @click="saveRoleMenus">
              {{ roleSaving ? '保存中…' : '保存授权' }}
            </button>
            <p v-if="!canGrant" class="hint">当前账号无授权写权限（gov.menu.grant），仅可查看。</p>
          </template>
        </div>
      </div>
    </section>
  </section>
</template>

<style scoped>
.panel {
  padding: 16px;
  background: var(--bg);
  border-radius: var(--radius-md);
}

.panel__head,
.matrix__head {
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

.panel__hint,
.hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.ends {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.ends__item {
  padding: 6px 12px;
  color: var(--ink-2);
  background: var(--panel-3);
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.ends__item--active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.layout {
  display: grid;
  grid-template-columns: minmax(260px, 1fr) minmax(320px, 1.2fr);
  gap: 16px;
  margin-bottom: 20px;
}

.tree {
  max-height: 460px;
  padding: 8px;
  overflow: auto;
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
  border-radius: 6px;
  cursor: pointer;
}

.tree__item:hover,
.tree__item--active {
  color: var(--accent);
  background: var(--accent-soft);
}

.tree__item--off {
  color: var(--ink-4);
}

.tree__label {
  flex: 1;
}

.tree__code {
  color: var(--ink-4);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
}

.tag {
  padding: 0 6px;
  font-size: 11px;
  line-height: 18px;
  color: var(--ink-3);
  background: var(--panel-3);
  border-radius: var(--radius-pill);
}

.tag--off {
  color: var(--warn);
  background: var(--warn-soft);
}

.editor {
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.form {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.form label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}

.form label.check {
  flex-direction: row;
  align-items: center;
  gap: 6px;
}

.form input,
.form select,
.tenant input {
  height: 32px;
  padding: 0 8px;
  font: inherit;
  border: 1px solid var(--border-strong);
  border-radius: 8px;
}

.form__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.btn {
  height: 32px;
  padding: 0 12px;
  color: #fff;
  background: var(--accent);
  border: 0;
  border-radius: 8px;
  cursor: pointer;
}

.btn--danger {
  background: var(--warn);
}

.link {
  color: var(--accent);
  background: none;
  border: 0;
  cursor: pointer;
}

.matrix {
  padding-top: 16px;
  border-top: 1px solid var(--border);
}

.matrix__head {
  align-items: flex-end;
}

.tenant {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}

.matrix__body {
  display: grid;
  grid-template-columns: minmax(240px, 0.8fr) minmax(300px, 1.2fr);
  gap: 16px;
}

.roles {
  padding: 0;
  margin: 0;
  overflow: auto;
  list-style: none;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.roles__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  padding: 8px 12px;
  font: inherit;
  color: var(--ink-2);
  text-align: left;
  background: none;
  border: 0;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
}

.roles__item--active {
  color: var(--accent);
  background: var(--accent-soft);
}

.roles__meta {
  color: var(--ink-4);
  font-size: 11px;
}

.checks {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 360px;
  padding: 8px;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.check-row {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 12px;
}

.warn {
  padding: 8px 12px;
  color: var(--warn);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.notice {
  padding: 8px 12px;
  color: var(--ok, #1a7f37);
  background: var(--ok-soft, #eaf7ee);
  border-radius: var(--radius-sm);
}

.empty {
  padding: 12px 0;
  color: var(--ink-3);
  font-size: var(--text-body);
  line-height: 1.7;
}

@media (max-width: 960px) {
  .layout,
  .matrix__body {
    grid-template-columns: 1fr;
  }
}
</style>
