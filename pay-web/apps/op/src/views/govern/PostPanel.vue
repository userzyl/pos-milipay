<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayDrawer } from '@pos-web/ui'
import { session } from '@/stores/instance'
import {
  createPost,
  fetchPosts,
  setPostStatus,
  updatePost,
  type PostDraft,
  type PostRow
} from '@/api/org'

/**
 * 岗位管理（§3.9、§5.6.3、§18.1）。
 *
 * 岗位是职责标签，不直接持有权限；权限仍由角色承载。岗位编码创建后不可改，
 * 与角色编码同口径：编码会进入审计与交接记录，改名不能让历史记录断链。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('sys.post.read')
const canCreate = auth.can('sys.post.create') && !readonly
const canEdit = auth.can('sys.post.edit') && !readonly
const canStatus = auth.can('sys.post.status') && !readonly

const tenantId = ref(auth.identity?.tenantId ?? '0')
const rows = ref<readonly PostRow[]>([])
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')
const keyword = ref('')
const status = ref('')
const drawerOpen = ref(false)
const editingId = ref<number | null>(null)
const busy = ref(false)

const form = reactive({ post_code: '', post_name: '', sort_no: 0, status: 'ACTIVE' })
const emptyText = computed(() =>
  canCreate
    ? '当前租户还没有岗位。点击「新建岗位」建立第一个职责标签。'
    : '当前租户还没有岗位；当前账号没有新建岗位权限。'
)

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  listError.value = ''
  try {
    rows.value = await fetchPosts(tenantId.value.trim(), {
      keyword: keyword.value.trim(),
      status: status.value
    })
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editingId.value = null
  form.post_code = ''
  form.post_name = ''
  form.sort_no = (rows.value.at(-1)?.sort_no ?? 0) + 10
  form.status = 'ACTIVE'
  actionError.value = ''
  notice.value = ''
  drawerOpen.value = true
}

function openEdit(row: PostRow): void {
  editingId.value = row.id
  form.post_code = row.post_code
  form.post_name = row.post_name
  form.sort_no = row.sort_no
  form.status = row.status
  actionError.value = ''
  notice.value = ''
  drawerOpen.value = true
}

function draft(): PostDraft {
  return {
    id: editingId.value ?? undefined,
    post_code: form.post_code.trim(),
    post_name: form.post_name.trim(),
    sort_no: Number(form.sort_no) || 0,
    status: form.status
  }
}

async function submit(): Promise<void> {
  actionError.value = ''
  notice.value = ''
  if (!form.post_code.trim() || !form.post_name.trim()) {
    actionError.value = '岗位编码与名称必填'
    return
  }
  busy.value = true
  try {
    if (editingId.value) {
      await updatePost(draft(), tenantId.value.trim(), createIdempotencyKey())
      notice.value = `已保存岗位「${form.post_name.trim()}」`
    } else {
      await createPost(draft(), tenantId.value.trim(), createIdempotencyKey())
      notice.value = `已新建岗位「${form.post_name.trim()}」`
    }
    drawerOpen.value = false
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

async function toggleStatus(row: PostRow): Promise<void> {
  const target = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const verb = target === 'DISABLED' ? '停用' : '启用'
  if (!window.confirm(`确认${verb}岗位「${row.post_name}」？已挂该岗位的账号保留历史记录。`)) return
  actionError.value = ''
  try {
    await setPostStatus(row.id, target, tenantId.value.trim(), createIdempotencyKey())
    notice.value = `已${verb}岗位「${row.post_name}」`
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
    <p class="empty">当前账号没有岗位读取权限（sys.post.read），入口不显示。</p>
  </section>

  <section v-else class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">岗位管理</h2>
        <p class="panel__hint">
          岗位是职责标签，不直接持有权限；权限仍由角色承载。岗位编码创建后不可改。
        </p>
      </div>
      <div class="panel__actions">
        <label v-if="auth.dataScope === 'PLATFORM'" class="tenant">
          租户 ID
          <input v-model="tenantId" maxlength="32" @change="load" />
        </label>
        <button v-if="canCreate" type="button" class="btn-primary" @click="openCreate">新建岗位</button>
      </div>
    </header>

    <div class="filters">
      <label class="field">
        关键字
        <input v-model="keyword" placeholder="岗位编码 / 名称" @keyup.enter="load" />
      </label>
      <label class="field">
        状态
        <select v-model="status">
          <option value="">全部</option>
          <option value="ACTIVE">正常</option>
          <option value="DISABLED">停用</option>
        </select>
      </label>
      <button type="button" class="btn-ghost" @click="load">查询</button>
    </div>

    <p v-if="listError" class="err" role="alert">{{ listError }}</p>
    <p v-if="actionError" class="err" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="info" role="status">{{ notice }}</p>

    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th scope="col">岗位编码</th>
            <th scope="col">岗位名称</th>
            <th scope="col">排序</th>
            <th scope="col">人数</th>
            <th scope="col">状态</th>
            <th scope="col">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="6" class="empty">正在加载岗位…</td>
          </tr>
          <tr v-else-if="rows.length === 0">
            <td colspan="6" class="empty">{{ emptyText }}</td>
          </tr>
          <tr v-for="row in rows" v-else :key="row.id">
            <td class="code">{{ row.post_code }}</td>
            <td>{{ row.post_name }}</td>
            <td class="num">{{ row.sort_no }}</td>
            <td class="num">{{ row.user_count }}</td>
            <td>
              <span class="tag" :class="{ 'tag--off': row.status !== 'ACTIVE' }">
                {{ row.status === 'ACTIVE' ? '正常' : '已停用' }}
              </span>
            </td>
            <td class="ops">
              <button v-if="canEdit" type="button" class="link" @click="openEdit(row)">编辑</button>
              <button v-if="canStatus" type="button" class="link" @click="toggleStatus(row)">
                {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <PayDrawer :open="drawerOpen" :title="editingId ? '编辑岗位' : '新建岗位'" width="md" @close="drawerOpen = false">
      <form class="form" @submit.prevent="submit">
        <label>岗位编码（创建后不可改）<input v-model="form.post_code" :disabled="!!editingId" maxlength="64" /></label>
        <label>岗位名称<input v-model="form.post_name" maxlength="64" /></label>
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

.panel__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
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

.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  margin-bottom: var(--space-3);
}

.btn-primary,
.btn-ghost {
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

.code,
.num {
  color: var(--ink-2);
  font-variant-numeric: tabular-nums;
}

.ops {
  display: flex;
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

.form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
</style>
