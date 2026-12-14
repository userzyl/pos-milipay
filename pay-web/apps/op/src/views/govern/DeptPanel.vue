<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayDrawer } from '@pos-web/ui'
import { session } from '@/stores/instance'
import {
  createDept,
  deleteDept,
  fetchDeptTree,
  setDeptStatus,
  updateDept,
  type DeptDraft,
  type DeptNode
} from '@/api/org'

/**
 * 部门管理（§3.9、§3.11、§18.1）：左树右表。
 *
 * 删除是逻辑删除；有子部门或人员时后端拒绝并给出原因。
 * 无权限只做减法：入口/按钮不渲染，不出现置灰按钮。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('sys.dept.read')
const canCreate = auth.can('sys.dept.create') && !readonly
const canEdit = auth.can('sys.dept.edit') && !readonly
const canStatus = auth.can('sys.dept.status') && !readonly
const canDelete = auth.can('sys.dept.delete') && !readonly

const tenantId = ref(auth.identity?.tenantId ?? '0')
const tree = ref<readonly DeptNode[]>([])
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')
const selectedId = ref<number | null>(null)
const drawerOpen = ref(false)
const editingId = ref<number | null>(null)
const busy = ref(false)

const form = reactive({
  parent_id: null as number | null,
  name: '',
  leader: '',
  sort_no: 0,
  status: 'ACTIVE'
})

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

const flatDepts = computed(() => flatten(tree.value))
const selected = computed(
  () => flatDepts.value.find((item) => item.node.id === selectedId.value)?.node ?? null
)
const tableRows = computed(() => {
  const base = selected.value ? selected.value.children : tree.value
  return flatten(base)
})
const drawerTitle = computed(() => (editingId.value ? '编辑部门' : '新建部门'))
const emptyTreeText = computed(() =>
  canCreate
    ? '当前租户还没有部门。点「新建部门」建立根部门。'
    : '当前租户还没有部门；当前账号没有新建部门权限。'
)
const emptyTableText = computed(() =>
  selected.value
    ? '该部门下暂无子部门；人员可在「人员管理」中挂到本部门。'
    : '暂无部门数据。'
)

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  listError.value = ''
  try {
    tree.value = await fetchDeptTree(tenantId.value.trim())
    if (selectedId.value && !flatDepts.value.some((item) => item.node.id === selectedId.value)) {
      selectedId.value = null
    }
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

function selectNode(node: DeptNode): void {
  selectedId.value = node.id
  actionError.value = ''
  notice.value = ''
}

function openCreate(parent: DeptNode | null): void {
  editingId.value = null
  form.parent_id = parent?.id ?? null
  form.name = ''
  form.leader = ''
  form.sort_no = (flatDepts.value.at(-1)?.node.sort_no ?? 0) + 10
  form.status = 'ACTIVE'
  actionError.value = ''
  notice.value = ''
  drawerOpen.value = true
}

function openEdit(node: DeptNode): void {
  editingId.value = node.id
  form.parent_id = node.parent_id
  form.name = node.name
  form.leader = node.leader ?? ''
  form.sort_no = node.sort_no
  form.status = node.status
  actionError.value = ''
  notice.value = ''
  drawerOpen.value = true
}

function draft(): DeptDraft {
  return {
    id: editingId.value ?? undefined,
    parent_id: form.parent_id,
    name: form.name,
    leader: form.leader || null,
    sort_no: Number(form.sort_no) || 0,
    status: form.status
  }
}

async function submit(): Promise<void> {
  actionError.value = ''
  notice.value = ''
  if (!form.name.trim()) {
    actionError.value = '部门名称必填'
    return
  }
  busy.value = true
  try {
    if (editingId.value) {
      await updateDept(draft(), tenantId.value.trim(), createIdempotencyKey())
      notice.value = `已保存部门「${form.name.trim()}」`
    } else {
      await createDept(draft(), tenantId.value.trim(), createIdempotencyKey())
      notice.value = `已新建部门「${form.name.trim()}」`
    }
    drawerOpen.value = false
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

async function toggleStatus(node: DeptNode): Promise<void> {
  const target = node.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const verb = target === 'DISABLED' ? '停用' : '启用'
  if (!window.confirm(`确认${verb}部门「${node.name}」？停用后人员归属不变，但新分配时应避开该部门。`)) {
    return
  }
  actionError.value = ''
  try {
    await setDeptStatus(node.id, target, tenantId.value.trim(), createIdempotencyKey())
    notice.value = `已${verb}部门「${node.name}」`
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function remove(node: DeptNode): Promise<void> {
  if (!window.confirm(`确认删除部门「${node.name}」？有子部门或人员时会被拒绝。`)) return
  actionError.value = ''
  try {
    await deleteDept(node.id, tenantId.value.trim(), createIdempotencyKey())
    notice.value = `已删除部门「${node.name}」（逻辑删除）`
    if (selectedId.value === node.id) selectedId.value = null
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <section v-if="!canRead" class="panel">
    <p class="empty">当前账号没有部门读取权限（sys.dept.read），入口不显示。</p>
  </section>

  <section v-else class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">部门管理</h2>
        <p class="panel__hint">
          部门决定人员归属与数据域收窄（DEPT）。<strong>删除是逻辑删除</strong>，
          有子部门或人员时拒绝；停用不改变既有归属。
        </p>
      </div>
      <div class="panel__actions">
        <label v-if="auth.dataScope === 'PLATFORM'" class="tenant">
          租户 ID
          <input v-model="tenantId" maxlength="32" @change="load" />
        </label>
        <button v-if="canCreate" type="button" class="btn-primary" @click="openCreate(selected)">
          {{ selected ? '新建子部门' : '新建部门' }}
        </button>
      </div>
    </header>

    <p v-if="listError" class="err" role="alert">{{ listError }}</p>
    <p v-if="actionError" class="err" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="info" role="status">{{ notice }}</p>

    <div class="layout">
      <aside class="tree" aria-label="部门树">
        <p v-if="loading" class="hint">正在加载部门…</p>
        <p v-else-if="flatDepts.length === 0" class="empty">{{ emptyTreeText }}</p>
        <button
          v-for="item in flatDepts"
          :key="item.node.id"
          type="button"
          class="tree__item"
          :class="{
            'tree__item--active': selectedId === item.node.id,
            'tree__item--off': item.node.status !== 'ACTIVE'
          }"
          :style="{ paddingLeft: `${12 + item.depth * 18}px` }"
          @click="selectNode(item.node)"
        >
          <span class="tree__label">{{ item.node.name }}</span>
          <span class="tree__meta">{{ item.node.user_count }} 人</span>
          <span v-if="item.node.status !== 'ACTIVE'" class="tag tag--off">已停用</span>
        </button>
      </aside>

      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th scope="col">部门</th>
              <th scope="col">负责人</th>
              <th scope="col">人数</th>
              <th scope="col">状态</th>
              <th scope="col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in tableRows" :key="item.node.id">
              <td>
                <span :style="{ paddingLeft: `${item.depth * 14}px` }">{{ item.node.name }}</span>
              </td>
              <td>{{ item.node.leader ?? '—' }}</td>
              <td class="num">{{ item.node.user_count }}</td>
              <td>
                <span class="tag" :class="{ 'tag--off': item.node.status !== 'ACTIVE' }">
                  {{ item.node.status === 'ACTIVE' ? '正常' : '已停用' }}
                </span>
              </td>
              <td class="ops">
                <button v-if="canCreate" type="button" class="link" @click="openCreate(item.node)">
                  加子部门
                </button>
                <button v-if="canEdit" type="button" class="link" @click="openEdit(item.node)">
                  编辑
                </button>
                <button
                  v-if="canStatus"
                  type="button"
                  class="link"
                  @click="toggleStatus(item.node)"
                >
                  {{ item.node.status === 'ACTIVE' ? '停用' : '启用' }}
                </button>
                <button v-if="canDelete" type="button" class="link link--danger" @click="remove(item.node)">
                  删除
                </button>
              </td>
            </tr>
            <tr v-if="tableRows.length === 0 && !loading">
              <td colspan="5" class="empty">{{ emptyTableText }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <PayDrawer :open="drawerOpen" :title="drawerTitle" width="md" @close="drawerOpen = false">
      <form class="form" @submit.prevent="submit">
        <label>
          上级部门
          <select v-model="form.parent_id">
            <option :value="null">（根部门）</option>
            <option
              v-for="item in flatDepts"
              :key="item.node.id"
              :value="item.node.id"
              :disabled="item.node.id === editingId"
            >
              {{ '—'.repeat(item.depth) }} {{ item.node.name }}
            </option>
          </select>
        </label>
        <label>部门名称<input v-model="form.name" maxlength="64" /></label>
        <label>负责人<input v-model="form.leader" maxlength="64" /></label>
        <label>排序<input v-model.number="form.sort_no" type="number" min="0" /></label>
        <label>
          状态
          <select v-model="form.status">
            <option value="ACTIVE">正常</option>
            <option value="DISABLED">停用</option>
          </select>
        </label>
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

.tenant {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: var(--text-label);
  color: var(--ink-3);
}

.tenant input,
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
  grid-template-columns: minmax(240px, 0.9fr) minmax(360px, 1.6fr);
  gap: 16px;
}

.tree {
  max-height: 520px;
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

.tree__item--off {
  color: var(--ink-4);
}

.tree__label {
  flex: 1;
}

.tree__meta {
  color: var(--ink-4);
  font-size: var(--text-label-sm);
}

.table-wrap {
  overflow: auto;
  background: var(--glass);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--text-body);
}

.table th,
.table td {
  padding: 10px 12px;
  text-align: left;
  border-bottom: 1px solid var(--border);
}

.table th {
  color: var(--ink-3);
  font-size: var(--text-label);
  font-weight: 600;
  background: var(--panel-2);
}

.table .num {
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

.link--danger {
  color: var(--down);
}

.btn-primary {
  height: 32px;
  padding: 0 16px;
  color: var(--on-accent);
  font: inherit;
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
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

.form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.form label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: var(--text-label);
  color: var(--ink-3);
}

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
