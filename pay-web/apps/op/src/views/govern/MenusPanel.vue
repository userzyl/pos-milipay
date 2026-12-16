<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, formatDateTime } from '@pos-web/shared'
import { PayModal } from '@pos-web/ui'
import { session } from '@/stores/instance'
import {
  createMenu,
  deleteMenu,
  fetchManagedRoles,
  fetchMenuTree,
  fetchRoleMenuCodes,
  saveRoleMenuCodes,
  setMenuStatus,
  updateMenu,
  type ManagedRole,
  type MenuDraft,
  type MenuEnd,
  type MenuNode,
  type MenuType
} from '@/api/menu-config'

/**
 * P-OP-11「菜单管理」（对齐 yudao / RuoYi-Vue-Pro 菜单管理）。
 *
 * 四端切换 + 查询（菜单名称 / 状态）+ 工具栏（新增 / 展开折叠 / 刷新）
 * + 树形表格（每行独立折叠、图标、排序、权限标识、路由地址、组件路径、状态开关、操作：修改 / 新增 / 删除）
 * + 新增/修改统一弹窗；角色菜单授权矩阵保留在下方。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('sys.menu.read')
const canCreate = auth.can('sys.menu.create') && !readonly
const canEdit = auth.can('sys.menu.edit') && !readonly
const canDelete = auth.can('sys.menu.delete') && !readonly
const canStatus = auth.can('sys.menu.status') && !readonly
const canRoleRead = auth.can('sys.menu.roleread') && auth.can('gov.role.read')
const canGrant = auth.can('sys.menu.grant') && !readonly

const ends: readonly { key: MenuEnd; label: string }[] = [
  { key: 'op', label: '平台运营' },
  { key: 'sp', label: '服务商' },
  { key: 'mch', label: '商户' },
  { key: 'dm', label: '直连商户' }
]

const end = ref<MenuEnd>('op')
const endLabel = computed(() => ends.find((item) => item.key === end.value)?.label ?? '平台运营')
const tree = ref<readonly MenuNode[]>([])
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')
const saving = ref(false)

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
  status: 'ACTIVE' as 'ACTIVE' | 'DISABLED',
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
const parentOf = computed(() => {
  const map = new Map<string, string | null>()
  for (const item of flatMenus.value) map.set(item.node.menu_code, item.node.parent_code ?? null)
  return map
})

/* ── 查询条件（搜索按钮生效） ─────────────────────────────── */
const searchForm = reactive({ keyword: '', status: '' })
const applied = reactive({ keyword: '', status: '' })

function onSearch(): void {
  applied.keyword = searchForm.keyword.trim()
  applied.status = searchForm.status
}

function onReset(): void {
  searchForm.keyword = ''
  searchForm.status = ''
  applied.keyword = ''
  applied.status = ''
}

/* ── 每行独立折叠 / 全局展开折叠 ─────────────────────────── */
const collapsedCodes = ref<Set<string>>(new Set())

function toggleCollapse(code: string): void {
  const next = new Set(collapsedCodes.value)
  if (next.has(code)) next.delete(code)
  else next.add(code)
  collapsedCodes.value = next
}

const parentCodes = computed(() =>
  flatMenus.value
    .filter((item) => item.node.children.length > 0)
    .map((item) => item.node.menu_code)
)

const anyExpanded = computed(() =>
  parentCodes.value.some((code) => !collapsedCodes.value.has(code))
)

function toggleAll(): void {
  collapsedCodes.value = anyExpanded.value
    ? new Set(parentCodes.value)
    : new Set<string>()
}

const visibleTreeMenus = computed<FlatMenu[]>(() => {
  const kw = applied.keyword.toLowerCase()
  const status = applied.status
  const filtering = Boolean(kw || status)
  if (!filtering) {
    return flatMenus.value.filter((item) => {
      let parent = item.node.parent_code
      while (parent) {
        if (collapsedCodes.value.has(parent)) return false
        parent = parentOf.value.get(parent) ?? null
      }
      return true
    })
  }
  const matched = new Set<string>()
  const addDescendants = (node: MenuNode): void => {
    matched.add(node.menu_code)
    for (const child of node.children) addDescendants(child)
  }
  for (const item of flatMenus.value) {
    const node = item.node
    const statusOk = !status || node.status === status
    const keywordOk =
      !kw ||
      node.title.toLowerCase().includes(kw) ||
      node.menu_code.toLowerCase().includes(kw) ||
      (node.path ?? '').toLowerCase().includes(kw) ||
      (node.permission_code ?? '').toLowerCase().includes(kw) ||
      (node.component ?? '').toLowerCase().includes(kw)
    if (statusOk && keywordOk) addDescendants(node)
  }
  // 命中节点自动带出祖先，保证树关系完整。
  for (const code of [...matched]) {
    let parent = parentOf.value.get(code) ?? null
    while (parent) {
      matched.add(parent)
      parent = parentOf.value.get(parent) ?? null
    }
  }
  return flatMenus.value.filter((item) => matched.has(item.node.menu_code))
})

const selected = computed(
  () => flatMenus.value.find((item) => item.node.menu_code === selectedCode.value)?.node ?? null
)
const endCodes = computed(() => new Set(flatMenus.value.map((item) => item.node.menu_code)))
const rolesWithGrants = computed(() => roles.value)
const emptyTreeText = computed(() =>
  canCreate
    ? '该端暂无菜单定义。可点「新增」创建一级菜单，或先切换端确认。'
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
    if (
      selectedCode.value &&
      !flatMenus.value.some((item) => item.node.menu_code === selectedCode.value)
    ) {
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
  collapsedCodes.value = new Set()
  onReset()
  tree.value = []
  await loadTree()
}

/* ── 新增 / 修改弹窗 ─────────────────────────────────────── */
function resetForm(): void {
  form.menu_code = ''
  form.parent_code = ''
  form.menu_type = 'MENU'
  form.title = ''
  form.path = ''
  form.component = ''
  form.icon = ''
  form.sort_no = (flatMenus.value.at(-1)?.node.sort_no ?? 0) + 10
  form.permission_code = ''
  form.status = 'ACTIVE'
  form.visible = true
  form.keep_alive = false
  form.external_link = ''
  actionError.value = ''
}

function openCreate(): void {
  if (!canCreate) return
  creating.value = true
  selectedCode.value = ''
  resetForm()
  notice.value = ''
}

function startCreateChild(parent: MenuNode): void {
  if (!canCreate) return
  openCreate()
  form.parent_code = parent.menu_code
}

function openEdit(node: MenuNode): void {
  if (!canEdit) return
  creating.value = false
  selectedCode.value = node.menu_code
  resetForm()
  form.menu_code = node.menu_code
  form.parent_code = node.parent_code ?? ''
  form.menu_type = node.menu_type
  form.title = node.title
  form.path = node.path ?? ''
  form.component = node.component ?? ''
  form.icon = node.icon ?? ''
  form.sort_no = node.sort_no
  form.permission_code = node.permission_code ?? ''
  form.status = node.status === 'DISABLED' ? 'DISABLED' : 'ACTIVE'
  form.visible = node.visible
  form.keep_alive = node.keep_alive
  form.external_link = node.external_link ?? ''
  notice.value = ''
}

function closeEditor(): void {
  creating.value = false
  selectedCode.value = ''
  actionError.value = ''
}

function draft(): MenuDraft {
  return {
    menu_code: form.menu_code.trim(),
    parent_code: form.parent_code || null,
    menu_type: form.menu_type,
    title: form.title.trim(),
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
    actionError.value = '菜单编码与菜单名称必填'
    return
  }
  if (!/^[a-z][a-z0-9._-]{2,63}$/.test(form.menu_code.trim())) {
    actionError.value = '菜单编码必须为小写字母/数字/点/下划线/短横线（3-64 位）'
    return
  }
  if (form.menu_type === 'BUTTON' && !form.permission_code.trim()) {
    actionError.value = '按钮类型必须填写权限标识'
    return
  }
  if (form.menu_type === 'MENU' && !form.path.trim()) {
    actionError.value = '菜单类型必须填写路由地址'
    return
  }
  const wasCreating = creating.value
  const previousStatus = wasCreating ? 'ACTIVE' : (selected.value?.status ?? 'ACTIVE')
  const targetStatus = form.status
  saving.value = true
  try {
    const saved = wasCreating
      ? await createMenu(draft(), createIdempotencyKey())
      : await updateMenu(draft(), createIdempotencyKey())
    if (targetStatus !== previousStatus) {
      await setMenuStatus(saved.menu_code, targetStatus)
    }
    notice.value = wasCreating ? `已新增菜单「${saved.title || form.title}」。` : `已修改菜单「${saved.title || form.title}」。`
    closeEditor()
    await loadTree()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  } finally {
    saving.value = false
  }
}

async function removeNode(node: MenuNode): Promise<void> {
  if (!canDelete) return
  if (node.children.length > 0) {
    actionError.value = '存在子菜单，请先删除子菜单。'
    return
  }
  if (!window.confirm(`确定删除菜单「${node.title}」（${node.menu_code}）？删除后同时移除角色授权关联。`)) {
    return
  }
  actionError.value = ''
  notice.value = ''
  try {
    await deleteMenu(node.menu_code, createIdempotencyKey())
    if (selectedCode.value === node.menu_code) closeEditor()
    notice.value = `已删除菜单「${node.title}」。`
    await loadTree()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

function revertSwitch(node: MenuNode, event?: Event): void {
  const input = event?.target as HTMLInputElement | null
  if (input) input.checked = node.status === 'ACTIVE'
}

async function toggleNodeStatus(node: MenuNode, event?: Event): Promise<void> {
  if (!canStatus) {
    revertSwitch(node, event)
    return
  }
  const target = node.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const verb = target === 'DISABLED' ? '停用' : '启用'
  if (
    !window.confirm(
      `确认${verb}菜单「${node.title}」（${node.menu_code}）？停用后该入口从所有角色菜单中隐藏。`
    )
  ) {
    revertSwitch(node, event)
    return
  }
  actionError.value = ''
  try {
    await setMenuStatus(node.menu_code, target)
    notice.value = `已${verb}菜单「${node.title}」。`
    await loadTree()
  } catch (caught) {
    revertSwitch(node, event)
    actionError.value = describeRequestError(caught)
  }
}

/* ── 角色菜单授权 ────────────────────────────────────────── */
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
 * 勾选联动（§18.1 角色菜单授权）：勾子节点自动带上祖先，勾父节点自动带上全部后代，
 * 取消父节点自动清空后代。半选状态由 UI 推导，服务端仍以完整 menu_codes 为准。
 */
function toggleChecked(code: string): void {
  const parentMap = new Map<string, string | null>()
  const childrenOf = new Map<string, string[]>()
  for (const item of flatMenus.value) {
    const nodeCode = item.node.menu_code
    parentMap.set(nodeCode, item.node.parent_code ?? null)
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
    const stack = [...(childrenOf.get(code) ?? [])]
    while (stack.length > 0) {
      const child = stack.pop()
      if (!child) continue
      next.add(child)
      stack.push(...(childrenOf.get(child) ?? []))
    }
    let cursor = parentMap.get(code) ?? null
    while (cursor) {
      next.add(cursor)
      cursor = parentMap.get(cursor) ?? null
    }
  }
  checkedCodes.value = [...next]
}

async function saveRoleMenus(): Promise<void> {
  if (!selectedRole.value) return
  const otherEnds = roleMenuAll.value.filter((code) => !endCodes.value.has(code))
  const merged = [...otherEnds, ...checkedCodes.value]
  if (
    !window.confirm(
      `确认把 ${selectedRole.value} 的「${endLabel.value}」菜单授权更新为 ${checkedCodes.value.length} 项？`
    )
  ) {
    return
  }
  roleSaving.value = true
  roleError.value = ''
  notice.value = ''
  try {
    const saved = await saveRoleMenuCodes(
      selectedRole.value,
      merged,
      createIdempotencyKey(),
      tenantId.value.trim() || '0'
    )
    roleMenuAll.value = saved.menu_codes
    checkedCodes.value = saved.menu_codes.filter((code) => endCodes.value.has(code))
    notice.value = `已保存角色 ${saved.role_code} 的菜单授权。`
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
    <p class="empty">当前账号没有菜单读取权限（sys.menu.read），入口不显示。</p>
  </section>

  <div v-else class="menu-admin">
    <section class="panel">
      <header class="panel__head">
        <div>
          <h2 class="panel__title">菜单管理</h2>
          <p class="panel__hint">
            维护各端菜单目录、页面与按钮权限；支持新增、修改、删除、启停与每行独立展开/折叠。
          </p>
        </div>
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

      <form class="search-bar" @submit.prevent="onSearch">
        <label class="search-field">
          <span>菜单名称</span>
          <input v-model="searchForm.keyword" type="search" placeholder="请输入菜单名称 / 路由 / 权限标识" />
        </label>
        <label class="search-field">
          <span>状态</span>
          <select v-model="searchForm.status">
            <option value="">全部状态</option>
            <option value="ACTIVE">开启</option>
            <option value="DISABLED">关闭</option>
          </select>
        </label>
        <div class="search-actions">
          <button type="submit" class="btn btn--primary">搜索</button>
          <button type="button" class="btn" @click="onReset">重置</button>
        </div>
      </form>

      <div class="toolbar">
        <button v-if="canCreate" type="button" class="btn btn--primary" @click="openCreate">新增</button>
        <button type="button" class="btn" @click="toggleAll">
          {{ anyExpanded ? '折叠全部' : '展开全部' }}
        </button>
        <button type="button" class="btn" :disabled="loading" @click="loadTree">刷新</button>
        <span class="toolbar__hint">{{ endLabel }} · 共 {{ flatMenus.length }} 项</span>
      </div>

      <p v-if="listError" class="warn" role="alert">{{ listError }}</p>
      <p v-if="actionError && !(creating || selected)" class="warn" role="alert">{{ actionError }}</p>
      <p v-if="notice" class="notice" role="status">{{ notice }}</p>

      <div class="table-wrap">
        <table class="menu-table">
          <thead>
            <tr>
              <th>菜单名称</th>
              <th>图标</th>
              <th class="num">排序</th>
              <th>权限标识</th>
              <th>路由地址</th>
              <th>组件路径</th>
              <th>状态</th>
              <th>创建时间</th>
              <th class="col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="loading">
              <td colspan="9" class="table-empty">正在加载菜单…</td>
            </tr>
            <tr v-else-if="flatMenus.length === 0">
              <td colspan="9" class="table-empty">{{ emptyTreeText }}</td>
            </tr>
            <tr v-else-if="visibleTreeMenus.length === 0">
              <td colspan="9" class="table-empty">没有匹配的菜单，可调整查询条件或点击重置。</td>
            </tr>
            <template v-else>
              <tr
                v-for="item in visibleTreeMenus"
                :key="item.node.menu_code"
                :class="{ 'is-off': item.node.status !== 'ACTIVE' }"
              >
              <td class="cell-name">
                <div class="tree-cell" :style="{ paddingLeft: `${item.depth * 20}px` }">
                  <button
                    v-if="item.node.children.length > 0"
                    type="button"
                    class="tree-toggle"
                    :aria-expanded="!collapsedCodes.has(item.node.menu_code)"
                    :aria-label="`${collapsedCodes.has(item.node.menu_code) ? '展开' : '折叠'} ${item.node.title}`"
                    @click="toggleCollapse(item.node.menu_code)"
                  >
                    <span
                      class="chevron"
                      :class="{ 'is-open': !collapsedCodes.has(item.node.menu_code) }"
                    >›</span>
                  </button>
                  <span v-else class="tree-spacer" />
                  <span class="node-title">{{ item.node.title }}</span>
                  <span class="node-code">{{ item.node.menu_code }}</span>
                </div>
              </td>
              <td>{{ item.node.icon || '—' }}</td>
              <td class="num">{{ item.node.sort_no }}</td>
              <td>
                <code v-if="item.node.permission_code">{{ item.node.permission_code }}</code>
                <span v-else class="muted">—</span>
              </td>
              <td>
                <code v-if="item.node.path">{{ item.node.path }}</code>
                <span v-else class="muted">—</span>
              </td>
              <td>
                <code v-if="item.node.component">{{ item.node.component }}</code>
                <span v-else class="muted">—</span>
              </td>
              <td>
                <label class="switch">
                  <input
                    type="checkbox"
                    :checked="item.node.status === 'ACTIVE'"
                    :disabled="!canStatus"
                    :aria-label="`${item.node.title} 状态`"
                    @change="toggleNodeStatus(item.node, $event)"
                  />
                  <span class="switch__track"><span class="switch__thumb" /></span>
                  <span class="switch__text">{{ item.node.status === 'ACTIVE' ? '开启' : '关闭' }}</span>
                </label>
              </td>
              <td class="time">{{ item.node.created_at ? formatDateTime(item.node.created_at) : '—' }}</td>
              <td class="col-actions">
                <button v-if="canEdit" type="button" class="link" @click="openEdit(item.node)">修改</button>
                <button v-if="canCreate" type="button" class="link" @click="startCreateChild(item.node)">新增</button>
                <button v-if="canDelete" type="button" class="link is-danger" @click="removeNode(item.node)">删除</button>
              </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
    </section>

    <section class="panel matrix">
      <header class="matrix__head">
        <div>
          <h3>角色菜单授权</h3>
          <p class="hint">
            左侧选角色，右侧勾选该端菜单。勾选父级自动勾选全部后代，勾选子级自动补祖先；保存时后端校验权限子集与互斥。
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
                <span class="node-code">{{ item.node.menu_code }}</span>
                <span class="tag">{{ item.node.menu_type }}</span>
                <span v-if="item.node.status !== 'ACTIVE'" class="tag tag--off">已停用</span>
              </span>
            </label>
            <button v-if="canGrant" type="button" class="btn btn--primary" :disabled="roleSaving" @click="saveRoleMenus">
              {{ roleSaving ? '保存中…' : '保存授权' }}
            </button>
            <p v-if="!canGrant" class="hint">当前账号无授权写权限（sys.menu.grant），仅可查看。</p>
          </template>
        </div>
      </div>
    </section>

    <PayModal
      :open="creating || selected !== null"
      :title="creating ? '新增菜单' : '修改菜单'"
      width="lg"
      @close="closeEditor"
    >
      <form id="menu-editor-form" class="menu-form" @submit.prevent="submit">
        <div class="menu-form__grid">
          <label class="menu-field menu-field--wide">
            <span>上级菜单</span>
            <select v-model="form.parent_code">
              <option value="">主类目（一级菜单）</option>
              <option
                v-for="item in flatMenus"
                :key="item.node.menu_code"
                :value="item.node.menu_code"
                :disabled="item.node.menu_code === form.menu_code"
              >
                {{ '　'.repeat(item.depth) }}{{ item.node.title }}（{{ item.node.menu_code }}）
              </option>
            </select>
          </label>

          <label class="menu-field menu-field--wide">
            <span class="req">菜单名称</span>
            <input v-model="form.title" maxlength="64" placeholder="请输入菜单名称" />
          </label>

          <div class="menu-field menu-field--wide">
            <span class="req">菜单类型</span>
            <div class="radio-group" role="radiogroup" aria-label="菜单类型">
              <label class="radio-chip" :class="{ 'is-active': form.menu_type === 'DIR' }">
                <input v-model="form.menu_type" type="radio" value="DIR" />
                <span>目录</span>
              </label>
              <label class="radio-chip" :class="{ 'is-active': form.menu_type === 'MENU' }">
                <input v-model="form.menu_type" type="radio" value="MENU" />
                <span>菜单</span>
              </label>
              <label class="radio-chip" :class="{ 'is-active': form.menu_type === 'BUTTON' }">
                <input v-model="form.menu_type" type="radio" value="BUTTON" />
                <span>按钮</span>
              </label>
            </div>
          </div>

          <label class="menu-field menu-field--wide">
            <span>菜单编码</span>
            <input
              v-model="form.menu_code"
              :disabled="!creating"
              maxlength="64"
              placeholder="小写字母/数字/点/下划线，如 op.gov.menus（创建后不可改）"
            />
          </label>

          <label class="menu-field">
            <span>菜单图标</span>
            <input v-model="form.icon" maxlength="64" placeholder="图标标识，如 home / channel" />
          </label>

          <label class="menu-field">
            <span class="req">路由地址</span>
            <input v-model="form.path" maxlength="128" placeholder="请输入路由地址，如 /admin/govern" />
          </label>

          <label class="menu-field">
            <span>组件路径</span>
            <input v-model="form.component" maxlength="128" placeholder="如 govern/MenusPanel" />
          </label>

          <label class="menu-field">
            <span>权限标识</span>
            <input v-model="form.permission_code" maxlength="64" placeholder="如 gov.menu.read（按钮必填）" />
          </label>

          <label class="menu-field">
            <span class="req">显示排序</span>
            <input v-model.number="form.sort_no" type="number" min="0" />
          </label>

          <div class="menu-field">
            <span>菜单状态</span>
            <div class="radio-group" role="radiogroup" aria-label="菜单状态">
              <label class="radio-chip" :class="{ 'is-active': form.status === 'ACTIVE' }">
                <input v-model="form.status" type="radio" value="ACTIVE" />
                <span>开启</span>
              </label>
              <label class="radio-chip" :class="{ 'is-active': form.status === 'DISABLED' }">
                <input v-model="form.status" type="radio" value="DISABLED" />
                <span>关闭</span>
              </label>
            </div>
          </div>

          <div class="menu-field">
            <span>显示状态</span>
            <div class="radio-group" role="radiogroup" aria-label="显示状态">
              <label class="radio-chip" :class="{ 'is-active': form.visible }">
                <input v-model="form.visible" type="radio" :value="true" />
                <span>显示</span>
              </label>
              <label class="radio-chip" :class="{ 'is-active': !form.visible }">
                <input v-model="form.visible" type="radio" :value="false" />
                <span>隐藏</span>
              </label>
            </div>
          </div>

          <label class="menu-field">
            <span>外链地址</span>
            <input v-model="form.external_link" maxlength="512" placeholder="https://...（可选）" />
          </label>

          <div class="menu-field">
            <span>页面缓存</span>
            <label class="check">
              <input v-model="form.keep_alive" type="checkbox" />
              <span>页面缓存（keep-alive）</span>
            </label>
          </div>
        </div>

        <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
        <p v-if="!creating && selected?.builtin" class="hint">
          内置菜单可修改展示字段与权限码；删除前需先删除其子菜单。
        </p>
      </form>
      <template #footer>
        <button type="button" class="btn" @click="closeEditor">取消</button>
        <button
          type="submit"
          form="menu-editor-form"
          class="btn btn--primary"
          :disabled="saving || !(creating ? canCreate : canEdit)"
        >
          {{ saving ? '保存中…' : '确定' }}
        </button>
      </template>
    </PayModal>
  </div>
</template>

<style scoped>
.menu-admin {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.panel {
  padding: 16px;
  background: var(--surface-1);
  border: 1px solid var(--border);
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
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.ends__item {
  padding: 5px 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.ends__item--active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.search-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 16px;
  align-items: flex-end;
  padding: 12px 14px;
  margin-bottom: 12px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.search-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 200px;
  color: var(--ink-3);
  font-size: 12px;
}

.search-field input,
.search-field select,
.menu-field input,
.menu-field select {
  height: 34px;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.search-field input:focus,
.search-field select:focus,
.menu-field input:focus,
.menu-field select:focus {
  outline: 2px solid var(--accent-soft);
  border-color: var(--accent);
}

.search-actions,
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.toolbar {
  margin-bottom: 10px;
}

.toolbar__hint {
  margin-left: auto;
  color: var(--ink-3);
  font-size: 12px;
}

.btn {
  height: 32px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.btn:hover {
  color: var(--accent);
  border-color: var(--accent);
}

.btn:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.btn--primary {
  color: var(--on-accent);
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border-color: transparent;
}

.btn--primary:hover {
  color: var(--on-accent);
  filter: brightness(1.05);
}

.warn,
.notice {
  padding: 8px 12px;
  margin: 0 0 10px;
  font-size: 13px;
  border-radius: var(--radius-sm);
}

.warn {
  color: var(--down);
  background: var(--down-soft);
  border: 1px solid var(--down-border, var(--border));
}

.notice {
  color: var(--up);
  background: var(--up-soft);
  border: 1px solid var(--border);
}

.table-wrap {
  overflow-x: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.menu-table {
  width: 100%;
  min-width: 1050px;
  border-collapse: collapse;
  font-size: 13px;
}

.menu-table th,
.menu-table td {
  padding: 9px 10px;
  text-align: left;
  vertical-align: middle;
  border-bottom: 1px solid var(--border);
}

.menu-table th {
  color: var(--ink-3);
  font-weight: 600;
  background: var(--surface-2);
  white-space: nowrap;
}

.menu-table tbody tr:hover {
  background: var(--surface-2);
}

.menu-table tbody tr:last-child td {
  border-bottom: 0;
}

.menu-table tbody tr.is-off .node-title {
  color: var(--ink-3);
}

.menu-table .num {
  width: 70px;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.menu-table .time {
  width: 160px;
  color: var(--ink-3);
  font-size: 12px;
  white-space: nowrap;
}

.table-empty {
  padding: 28px 12px !important;
  color: var(--ink-3);
  text-align: center !important;
}

.cell-name {
  min-width: 260px;
}

.tree-cell {
  display: flex;
  gap: 6px;
  align-items: center;
}

.tree-toggle,
.tree-spacer {
  display: inline-flex;
  flex: 0 0 20px;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  padding: 0;
  color: var(--ink-3);
  background: transparent;
  border: 0;
  cursor: pointer;
}

.chevron {
  display: inline-block;
  font-size: 18px;
  line-height: 1;
  transform: rotate(0deg);
  transition: transform var(--dur-fast) ease;
}

.chevron.is-open {
  transform: rotate(90deg);
}

.node-title {
  color: var(--ink-1);
  font-weight: 500;
}

.node-code {
  margin-left: 6px;
  color: var(--ink-4);
  font-family: var(--font-mono, ui-monospace, monospace);
  font-size: 11px;
}

.menu-table code {
  padding: 1px 5px;
  color: var(--ink-2);
  font-family: var(--font-mono, ui-monospace, monospace);
  font-size: 12px;
  background: var(--surface-2);
  border-radius: var(--radius-xs, 4px);
  overflow-wrap: anywhere;
}

.muted {
  color: var(--ink-4);
}

.switch {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  cursor: pointer;
}

.switch input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
}

.switch__track {
  position: relative;
  display: inline-block;
  width: 34px;
  height: 18px;
  background: var(--border-strong);
  border-radius: 999px;
  transition: background-color var(--dur-fast) ease;
}

.switch__thumb {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 14px;
  height: 14px;
  background: #fff;
  border-radius: 50%;
  transition: transform var(--dur-fast) ease;
}

.switch input:checked + .switch__track {
  background: var(--accent);
}

.switch input:checked + .switch__track .switch__thumb {
  transform: translateX(16px);
}

.switch input:disabled + .switch__track {
  opacity: 0.55;
}

.switch__text {
  color: var(--ink-2);
  font-size: 12px;
}

.col-actions {
  width: 150px;
  white-space: nowrap;
}

.link {
  padding: 0;
  margin-right: 10px;
  color: var(--accent);
  font-family: inherit;
  font-size: 13px;
  background: none;
  border: 0;
  cursor: pointer;
}

.link:hover {
  text-decoration: underline;
}

.link.is-danger {
  color: var(--down);
}

.link:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.matrix {
  margin-top: 2px;
}

.matrix__head h3 {
  margin: 0 0 4px;
  font-size: var(--text-section);
}

.tenant {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  color: var(--ink-3);
  font-size: 12px;
}

.tenant input {
  height: 30px;
  padding: 0 8px;
  color: var(--ink-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.matrix__body {
  display: grid;
  grid-template-columns: minmax(200px, 0.8fr) minmax(0, 1.6fr);
  gap: 14px;
}

.roles {
  padding: 6px;
  margin: 0;
  overflow-y: auto;
  list-style: none;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.roles__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  padding: 8px 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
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
  padding: 8px 10px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.check-row {
  display: flex;
  gap: 6px;
  align-items: center;
  color: var(--ink-2);
  font-size: 13px;
}

.tag {
  display: inline-block;
  padding: 0 6px;
  margin-left: 4px;
  color: var(--ink-3);
  font-size: 11px;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
}

.tag--off {
  color: var(--down);
}

.empty {
  margin: 0;
  color: var(--ink-3);
  font-size: 13px;
}

.menu-form__grid {
  display: grid;
  gap: 12px 16px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.menu-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--ink-3);
  font-size: 12px;
}

.menu-field--wide {
  grid-column: 1 / -1;
}

.menu-field .req::before {
  margin-right: 3px;
  color: var(--down);
  content: '*';
}

.menu-field input:disabled {
  background: var(--surface-2);
  opacity: 0.75;
}

.radio-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.radio-chip {
  display: inline-flex;
  align-items: center;
  padding: 5px 14px;
  color: var(--ink-2);
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.radio-chip input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
}

.radio-chip.is-active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.check {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  height: 34px;
  color: var(--ink-2);
  font-size: 13px;
}

.form-error {
  padding: 8px 12px;
  margin: 12px 0 0;
  color: var(--down);
  font-size: 13px;
  background: var(--down-soft);
  border: 1px solid var(--down-border, var(--border));
  border-radius: var(--radius-sm);
}

.menu-form .hint {
  margin-top: 10px;
}

@media (width <= 900px) {
  .matrix__body {
    grid-template-columns: 1fr;
  }

  .menu-form__grid {
    grid-template-columns: 1fr;
  }
}
</style>
