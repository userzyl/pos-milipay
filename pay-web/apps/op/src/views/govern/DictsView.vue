<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { PayDataTable, PayModal, type PayTableColumn } from '@pos-web/ui'
import { session } from '@/stores/instance'
import {
  dictTypes,
  exportCsv,
  removeDictType,
  resetOverrides,
  saveDictType,
  type EditableDictEntry,
  type EditableDictType
} from '@/stores/dict-admin'

/**
 * 数据字典（平台治理 → 配置与运维 → 数据字典）。
 *
 * 按通用后台（对齐 yudao）的字典管理范式重构：
 *   1. 上半区是「字典类型」标准列表：查询条件（名称 / 类型编码 / 状态）+ 工具栏（新增 / 导出 / 恢复内置）
 *      + 表格（字典名称、字典类型、状态、备注、创建时间、操作：修改 / 数据 / 删除）；
 *   2. 点「数据」进入该类型的「字典数据」弹窗：查询（标签 / 键值 / 状态）+ 工具栏（新增 / 全部启用 /
 *      全部停用 / 导出）+ 表格（字典标签、键值、色调、状态、备注、操作：修改 / 删除）；
 *   3. 所有编辑均通过弹窗完成，颜色、圆角、边框全部走设计令牌，与全站保持一致。
 *
 * 数据边界：内置字典来自 `@pos-web/shared`（编译期常量），这里的修改写入 localStorage 覆盖层并立即生效，
 * 页面顶部已明确提示“仅当前浏览器生效”。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('gov.dict.read')
const canWrite = auth.can('gov.dict.write') && !readonly

/* ── 字典类型列表筛选状态 ─────────────────────────────────── */
const filters = reactive({ name: '', code: '', status: '' })

const nowText = (): string => {
  const d = new Date()
  const pad = (n: number): string => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

interface DictTypeRow extends Record<string, unknown> {
  readonly kind: string
  readonly label: string
  readonly code: string
  readonly enabled: boolean
  readonly remark: string
  readonly createdAt: string
  readonly entryCount: number
  readonly custom: boolean
}

const typeRows = computed<DictTypeRow[]>(() => {
  const name = filters.name.trim().toLowerCase()
  const code = filters.code.trim().toLowerCase()
  return dictTypes.value
    .filter((type) => {
      const enabled = type.enabled !== false
      if (filters.status === 'enabled' && !enabled) return false
      if (filters.status === 'disabled' && enabled) return false
      if (name && !type.label.toLowerCase().includes(name)) return false
      if (code && !type.code.toLowerCase().includes(code) && !type.kind.toLowerCase().includes(code)) {
        return false
      }
      return true
    })
    .map((type) => ({
      kind: type.kind,
      label: type.label,
      code: type.code,
      enabled: type.enabled !== false,
      remark: type.remark ?? '',
      createdAt: type.createdAt ?? '系统内置',
      entryCount: type.entries.length,
      custom: type.custom
    }))
})

const columns: readonly PayTableColumn[] = [
  { key: 'label', title: '字典名称', dataIndex: 'label', width: 180, priority: 1 },
  { key: 'code', title: '字典类型', dataIndex: 'code', width: 200, priority: 1 },
  { key: 'enabled', title: '状态', dataIndex: 'enabled', width: 100, priority: 1 },
  { key: 'entryCount', title: '条目数', dataIndex: 'entryCount', width: 90, align: 'right', priority: 2 },
  { key: 'remark', title: '备注', dataIndex: 'remark', width: 220, priority: 2 },
  { key: 'createdAt', title: '创建时间', dataIndex: 'createdAt', width: 170, priority: 3 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 190, priority: 1 }
]

function typeOf(record: Record<string, unknown>): EditableDictType | undefined {
  return dictTypes.value.find((item) => item.kind === String(record['kind'] ?? ''))
}

const notice = ref('')
const actionError = ref('')

function onSearch(): void {
  actionError.value = ''
}

function onReset(): void {
  filters.name = ''
  filters.code = ''
  filters.status = ''
  actionError.value = ''
}

/* ── 字典类型弹窗（新增 / 修改） ─────────────────────────── */
const typeModalOpen = ref(false)
const typeEditing = ref<EditableDictType | null>(null)
const typeError = ref('')
const typeForm = reactive({
  kind: '',
  label: '',
  code: '',
  remark: '',
  enabled: true
})

function openCreateType(): void {
  if (!canWrite) return
  typeEditing.value = null
  typeForm.kind = ''
  typeForm.label = ''
  typeForm.code = ''
  typeForm.remark = ''
  typeForm.enabled = true
  typeError.value = ''
  typeModalOpen.value = true
}

function openEditType(record: Record<string, unknown>): void {
  if (!canWrite) return
  const type = typeOf(record)
  if (!type) return
  typeEditing.value = type
  typeForm.kind = type.kind
  typeForm.label = type.label
  typeForm.code = type.code
  typeForm.remark = type.remark ?? ''
  typeForm.enabled = type.enabled !== false
  typeError.value = ''
  typeModalOpen.value = true
}

function saveType(): void {
  const label = typeForm.label.trim()
  const code = typeForm.code.trim().toLowerCase().replace(/[^a-z0-9_]/g, '_')
  const editing = typeEditing.value
  const kind = editing ? editing.kind : `custom:${code || Date.now()}`
  if (!label) {
    typeError.value = '请填写字典名称'
    return
  }
  if (!code) {
    typeError.value = '请填写字典类型编码（小写字母、数字、下划线）'
    return
  }
  if (!editing && dictTypes.value.some((item) => item.code === code || item.kind === kind)) {
    typeError.value = '该字典类型编码已存在'
    return
  }
  saveDictType({
    kind,
    label,
    code,
    custom: editing ? editing.custom : true,
    enabled: typeForm.enabled,
    remark: typeForm.remark.trim(),
    createdAt: editing?.createdAt ?? nowText(),
    entries: editing ? editing.entries : []
  })
  typeModalOpen.value = false
  notice.value = editing ? `已保存字典类型「${label}」。` : `已新增字典类型「${label}」，可继续点「数据」维护条目。`
}

function deleteType(record: Record<string, unknown>): void {
  if (!canWrite) return
  const type = typeOf(record)
  if (!type) return
  if (!type.custom) {
    actionError.value = '内置字典类型不可删除；如需隐藏可停用类型或停用其条目。'
    return
  }
  if (!window.confirm(`确定删除自定义字典类型「${type.label}」及其 ${type.entries.length} 个条目？`)) {
    return
  }
  removeDictType(type.kind)
  notice.value = `已删除自定义字典类型「${type.label}」。`
}

function resetAll(): void {
  if (!canWrite) return
  if (!window.confirm('确定把全部字典恢复为系统内置？本地修改（含自定义类型）会被清空。')) return
  resetOverrides()
  notice.value = '已恢复系统内置字典。'
}

function exportTypes(): void {
  const csv = exportCsv(dictTypes.value)
  const blob = new Blob([`\ufeff${csv}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = 'dict-types.csv'
  link.click()
  URL.revokeObjectURL(url)
  notice.value = '已导出全部字典类型与条目为 CSV。'
}

/* ── 字典数据弹窗（某类型下的条目） ─────────────────────── */
const dataModalOpen = ref(false)
const activeKind = ref('')
const activeType = computed(() => dictTypes.value.find((item) => item.kind === activeKind.value) ?? null)
const entryModalSubtitle = computed(() => `字典类型：${activeType.value?.label ?? ''}`)
const dataFilters = reactive({ keyword: '', status: '' })

const TONE_OPTIONS: readonly { value: EditableDictEntry['tone']; label: string }[] = [
  { value: 'default', label: '默认（灰）' },
  { value: 'success', label: '成功（绿）' },
  { value: 'processing', label: '进行中（蓝）' },
  { value: 'warning', label: '警告（橙）' },
  { value: 'error', label: '错误（红）' }
]
const TONE_LABEL: Readonly<Record<string, string>> = Object.fromEntries(
  TONE_OPTIONS.map((item) => [item.value, item.label])
)

interface DictDataRow extends Record<string, unknown> {
  readonly code: string
  readonly label: string
  readonly tone: string
  readonly enabled: boolean
  readonly remark: string
}

const dataRows = computed<DictDataRow[]>(() => {
  const type = activeType.value
  if (!type) return []
  const kw = dataFilters.keyword.trim().toLowerCase()
  return type.entries
    .filter((entry) => {
      const enabled = entry.enabled !== false
      if (dataFilters.status === 'enabled') return enabled
      if (dataFilters.status === 'disabled') return !enabled
      return true
    })
    .filter(
      (entry) =>
        !kw ||
        entry.label.toLowerCase().includes(kw) ||
        entry.code.toLowerCase().includes(kw) ||
        (entry.remark ?? '').toLowerCase().includes(kw)
    )
    .map((entry) => ({
      code: entry.code,
      label: entry.label,
      tone: entry.tone,
      enabled: entry.enabled !== false,
      remark: entry.remark ?? ''
    }))
})

const dataColumns: readonly PayTableColumn[] = [
  { key: 'label', title: '字典标签', dataIndex: 'label', width: 160, priority: 1 },
  { key: 'code', title: '字典键值', dataIndex: 'code', width: 180, priority: 1 },
  { key: 'tone', title: '色调', dataIndex: 'tone', width: 110, priority: 2 },
  { key: 'enabled', title: '状态', dataIndex: 'enabled', width: 90, priority: 1 },
  { key: 'remark', title: '备注', dataIndex: 'remark', width: 220, priority: 2 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 140, priority: 1 }
]

const entryEditing = ref<EditableDictEntry | null>(null)
const entryFormOpen = ref(false)
const entryError = ref('')
const entryForm = reactive({
  code: '',
  label: '',
  tone: 'default' as EditableDictEntry['tone'],
  enabled: true,
  remark: ''
})

function openData(record: Record<string, unknown>): void {
  activeKind.value = String(record['kind'] ?? '')
  dataFilters.keyword = ''
  dataFilters.status = ''
  dataModalOpen.value = true
  entryFormOpen.value = false
}

function writeEntries(entries: EditableDictEntry[]): void {
  const type = activeType.value
  if (!type) return
  saveDictType({ ...type, entries })
}

function openCreateEntry(): void {
  if (!canWrite) return
  entryEditing.value = null
  entryForm.code = ''
  entryForm.label = ''
  entryForm.tone = 'default'
  entryForm.enabled = true
  entryForm.remark = ''
  entryError.value = ''
  entryFormOpen.value = true
}

function openEditEntry(record: Record<string, unknown>): void {
  if (!canWrite) return
  const type = activeType.value
  const entry = type?.entries.find((item) => item.code === String(record['code'] ?? ''))
  if (!entry) return
  entryEditing.value = entry
  entryForm.code = entry.code
  entryForm.label = entry.label
  entryForm.tone = entry.tone
  entryForm.enabled = entry.enabled !== false
  entryForm.remark = entry.remark ?? ''
  entryError.value = ''
  entryFormOpen.value = true
}

function saveEntry(): void {
  const type = activeType.value
  if (!type) return
  const code = entryForm.code.trim()
  const label = entryForm.label.trim()
  if (!code || !label) {
    entryError.value = '字典键值与字典标签必填'
    return
  }
  const editing = entryEditing.value
  if (!editing && type.entries.some((item) => item.code === code)) {
    entryError.value = '该字典键值已存在'
    return
  }
  const next: EditableDictEntry = {
    code,
    label,
    tone: entryForm.tone,
    enabled: entryForm.enabled,
    remark: entryForm.remark.trim() || undefined
  }
  const entries = editing
    ? type.entries.map((item) => (item.code === editing.code ? next : item))
    : [...type.entries, next]
  writeEntries(entries)
  entryFormOpen.value = false
  notice.value = `已保存字典数据「${label}」。`
}

function deleteEntry(record: Record<string, unknown>): void {
  const type = activeType.value
  if (!type || !canWrite) return
  const code = String(record['code'] ?? '')
  if (!window.confirm(`确定删除字典数据「${String(record['label'] ?? code)}」？`)) return
  writeEntries(type.entries.filter((item) => item.code !== code))
  notice.value = '已删除字典数据。'
}

function batchSetEnabled(enabled: boolean): void {
  const type = activeType.value
  if (!type || !canWrite) return
  const codes = new Set(dataRows.value.map((row) => row.code))
  writeEntries(type.entries.map((item) => (codes.has(item.code) ? { ...item, enabled } : item)))
  notice.value = `已把当前列表的 ${codes.size} 个条目全部${enabled ? '启用' : '停用'}。`
}

function exportActiveData(): void {
  const type = activeType.value
  if (!type) return
  const csv = exportCsv([type])
  const blob = new Blob([`\ufeff${csv}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `dict-${type.code}.csv`
  link.click()
  URL.revokeObjectURL(url)
  notice.value = `已导出「${type.label}」字典数据。`
}

</script>

<template>
  <section class="crud-page dict-page">
    <header class="crud-page__head">
      <div>
        <h1 class="crud-page__title">数据字典</h1>
        <p class="crud-page__desc">
          统一维护全站状态、类型、下拉选项的中文显示与启停。修改后全站立即生效。
        </p>
      </div>
      <div class="dict-toolbar">
        <button v-if="canWrite" type="button" class="dict-btn" @click="resetAll">恢复内置</button>
        <button v-if="canRead" type="button" class="dict-btn" @click="exportTypes">导出</button>
        <button v-if="canWrite" type="button" class="dict-btn is-primary" @click="openCreateType">
          新增
        </button>
      </div>
    </header>

    <p class="dict-note">
      当前为本地演示数据，正式环境由后端字典服务提供。此处的修改保存在当前浏览器（localStorage），不会影响其他运营账号。
    </p>

    <p v-if="notice" class="dict-alert is-info" role="status">{{ notice }}</p>
    <p v-if="actionError" class="dict-alert is-error" role="alert">{{ actionError }}</p>

    <p v-if="!canRead" class="dict-alert is-error">
      当前账号没有数据字典的读取权限，请向管理员申请「数据字典读取」（gov.dict.read）。
    </p>

    <template v-else>
      <form class="dict-query" @submit.prevent="onSearch">
        <label class="dict-query__field">
          <span>字典名称</span>
          <input v-model="filters.name" type="search" placeholder="请输入字典名称" />
        </label>
        <label class="dict-query__field">
          <span>字典类型</span>
          <input v-model="filters.code" type="search" placeholder="请输入字典类型编码" />
        </label>
        <label class="dict-query__field">
          <span>状态</span>
          <select v-model="filters.status">
            <option value="">全部状态</option>
            <option value="enabled">启用</option>
            <option value="disabled">停用</option>
          </select>
        </label>
        <div class="dict-query__actions">
          <button type="submit" class="dict-btn is-primary">查询</button>
          <button type="button" class="dict-btn" @click="onReset">重置</button>
        </div>
      </form>

      <PayDataTable
        :searchable="false"
        :columns="columns"
        :rows="typeRows"
        row-key="kind"
        :loading="false"
        :total="typeRows.length"
        empty-text="没有符合条件的字典类型，可调整查询条件或点击「新增」创建。"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'enabled'">
            <span class="dict-pill" :class="record['enabled'] ? 'is-on' : 'is-off'">
              {{ record['enabled'] ? '启用' : '停用' }}
            </span>
          </template>
          <template v-else-if="column.key === 'remark'">
            {{ record['remark'] || '—' }}
          </template>
          <template v-else-if="column.key === 'entryCount'">
            <span class="tabular">{{ record['entryCount'] }}</span>
          </template>
        </template>
        <template #actions="{ record }">
          <button v-if="canWrite" type="button" class="dict-link" @click="openEditType(record)">
            修改
          </button>
          <button type="button" class="dict-link" @click="openData(record)">数据</button>
          <button
            v-if="canWrite && record['custom']"
            type="button"
            class="dict-link is-danger"
            @click="deleteType(record)"
          >
            删除
          </button>
        </template>
      </PayDataTable>
    </template>

    <!-- 字典类型新增 / 修改 -->
    <PayModal
      :open="typeModalOpen"
      :title="typeEditing ? '修改字典类型' : '新增字典类型'"
      width="md"
      @close="typeModalOpen = false"
    >
      <form class="dict-form" @submit.prevent="saveType">
        <label class="dict-field">
          <span>字典名称 <em>*</em></span>
          <input v-model="typeForm.label" maxlength="64" placeholder="如：渠道类型" />
        </label>
        <label class="dict-field">
          <span>字典类型编码 <em>*</em></span>
          <input
            v-model="typeForm.code"
            :disabled="Boolean(typeEditing && !typeEditing.custom)"
            maxlength="64"
            placeholder="小写字母、数字、下划线，如 channel_type"
          />
        </label>
        <label class="dict-field">
          <span>状态</span>
          <select v-model="typeForm.enabled">
            <option :value="true">启用</option>
            <option :value="false">停用</option>
          </select>
        </label>
        <label class="dict-field dict-field--wide">
          <span>备注</span>
          <textarea v-model="typeForm.remark" rows="3" maxlength="200" placeholder="这个字典用在哪里、有什么口径" />
        </label>
        <p v-if="typeError" class="dict-error" role="alert">{{ typeError }}</p>
        <div class="dict-form__actions">
          <button type="button" class="dict-btn" @click="typeModalOpen = false">取消</button>
          <button type="submit" class="dict-btn is-primary">保存</button>
        </div>
      </form>
    </PayModal>

    <!-- 字典数据管理（某类型下的条目） -->
    <PayModal
      :open="dataModalOpen"
      :title="`字典数据 · ${activeType?.label ?? ''}`"
      :subtitle="`字典类型：${activeType?.code ?? ''}，共 ${activeType?.entries.length ?? 0} 个条目`"
      width="lg"
      @close="dataModalOpen = false"
    >
      <div class="dict-data">
        <form class="dict-query" @submit.prevent="() => {}">
          <label class="dict-query__field">
            <span>关键字</span>
            <input v-model="dataFilters.keyword" type="search" placeholder="搜索标签 / 键值 / 备注" />
          </label>
          <label class="dict-query__field">
            <span>状态</span>
            <select v-model="dataFilters.status">
              <option value="">全部状态</option>
              <option value="enabled">启用</option>
              <option value="disabled">停用</option>
            </select>
          </label>
          <div class="dict-query__actions">
            <button v-if="canWrite" type="button" class="dict-btn is-primary" @click="openCreateEntry">
              新增数据
            </button>
            <button v-if="canWrite" type="button" class="dict-btn" @click="batchSetEnabled(true)">
              全部启用
            </button>
            <button v-if="canWrite" type="button" class="dict-btn" @click="batchSetEnabled(false)">
              全部停用
            </button>
            <button type="button" class="dict-btn" @click="exportActiveData">导出</button>
          </div>
        </form>


        <PayDataTable
          :searchable="false"
          :columns="dataColumns"
          :rows="dataRows"
          row-key="code"
          :total="dataRows.length"
          empty-text="该字典类型下还没有符合条件的条目，可点击「新增数据」添加。"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'tone'">
              <span class="dict-pill" :class="`tone-${String(record['tone'] ?? 'default')}`">
                {{ TONE_LABEL[String(record['tone'] ?? 'default')] ?? '默认（灰）' }}
              </span>
            </template>
            <template v-else-if="column.key === 'enabled'">
              <span class="dict-pill" :class="record['enabled'] ? 'is-on' : 'is-off'">
                {{ record['enabled'] ? '启用' : '停用' }}
              </span>
            </template>
            <template v-else-if="column.key === 'remark'">
              {{ record['remark'] || '—' }}
            </template>
          </template>
          <template #actions="{ record }">
            <button v-if="canWrite" type="button" class="dict-link" @click="openEditEntry(record)">
              修改
            </button>
            <button v-if="canWrite" type="button" class="dict-link is-danger" @click="deleteEntry(record)">
              删除
            </button>
          </template>
        </PayDataTable>
      </div>
    </PayModal>

    <!-- 字典数据新增 / 修改（统一弹窗） -->
    <PayModal
      :open="entryFormOpen && canWrite"
      :title="entryEditing ? '修改字典数据' : '新增字典数据'"
      :subtitle="entryModalSubtitle"
      width="lg"
      @close="entryFormOpen = false"
    >
      <form class="dict-form" @submit.prevent="saveEntry">
        <label class="dict-field">
          <span>字典标签 <em>*</em></span>
          <input v-model="entryForm.label" maxlength="64" placeholder="中文显示名" />
        </label>
        <label class="dict-field">
          <span>字典键值 <em>*</em></span>
          <input v-model="entryForm.code" maxlength="64" placeholder="如 ONLINE" />
        </label>
        <label class="dict-field">
          <span>色调</span>
          <select v-model="entryForm.tone">
            <option v-for="opt in TONE_OPTIONS" :key="opt.value" :value="opt.value">
              {{ opt.label }}
            </option>
          </select>
        </label>
        <label class="dict-field">
          <span>状态</span>
          <select v-model="entryForm.enabled">
            <option :value="true">启用</option>
            <option :value="false">停用</option>
          </select>
        </label>
        <label class="dict-field">
          <span>备注</span>
          <input v-model="entryForm.remark" maxlength="200" placeholder="说明该码的使用场景（可选）" />
        </label>
        <p v-if="entryError" class="dict-error dict-field--wide" role="alert">{{ entryError }}</p>
        <div class="dict-form__actions dict-field--wide">
          <button type="button" class="dict-btn" @click="entryFormOpen = false">取消</button>
          <button type="submit" class="dict-btn is-primary">保存</button>
        </div>
      </form>
    </PayModal>

  </section>
</template>

<style scoped>
.dict-page {
  gap: var(--space-4);
}

.dict-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.dict-note {
  padding: 10px 14px;
  margin: 0 0 var(--space-3);
  color: var(--warn);
  font-size: var(--text-label-sm);
  line-height: 1.6;
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-left: 3px solid var(--warn);
  border-radius: var(--radius-md);
}

.dict-alert {
  padding: 8px 12px;
  margin: 0 0 var(--space-3);
  font-size: var(--text-label);
  border: 1px solid;
  border-radius: var(--radius-md);
}

.dict-alert.is-info {
  color: var(--info);
  background: var(--info-soft);
  border-color: var(--info-border);
}

.dict-alert.is-error {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}

.dict-query {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3) var(--space-4);
  align-items: flex-end;
  padding: var(--space-3) var(--space-4);
  margin-bottom: var(--space-3);
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

.dict-query__field {
  display: flex;
  flex: 0 1 220px;
  flex-direction: column;
  gap: 4px;
  min-width: 160px;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.dict-query__field input,
.dict-query__field select {
  height: 34px;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.dict-query__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.dict-btn {
  height: 34px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-weight: 600;
  font-size: var(--text-label);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.dict-btn:hover {
  color: var(--accent);
  border-color: var(--accent);
}

.dict-btn.is-primary {
  color: var(--on-accent);
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border-color: transparent;
}

.dict-btn.is-primary:hover {
  color: var(--on-accent);
  filter: brightness(1.06);
}

.dict-link {
  padding: 0;
  margin-right: 10px;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: none;
  border: 0;
  cursor: pointer;
}

.dict-link:hover {
  text-decoration: underline;
}

.dict-link.is-danger {
  color: var(--down);
}

.dict-pill {
  display: inline-flex;
  align-items: center;
  padding: 1px 8px;
  font-size: var(--text-caption);
  border-radius: var(--radius-pill);
}

.dict-pill.is-on {
  color: var(--up);
  background: var(--up-soft);
}

.dict-pill.is-off {
  color: var(--ink-3);
  background: var(--surface-2);
}

.dict-pill.tone-success {
  color: var(--up);
  background: var(--up-soft);
}

.dict-pill.tone-processing {
  color: var(--info);
  background: var(--info-soft);
}

.dict-pill.tone-warning {
  color: var(--warn);
  background: var(--warn-soft);
}

.dict-pill.tone-error {
  color: var(--down);
  background: var(--down-soft);
}

.dict-pill.tone-default {
  color: var(--ink-3);
  background: var(--surface-2);
}

.dict-form,
.dict-entry-form {
  display: grid;
  gap: 12px 16px;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
}

.dict-entry-form {
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}

.dict-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.dict-field--wide {
  grid-column: 1 / -1;
}

.dict-field em {
  color: var(--down);
  font-style: normal;
}

.dict-field input,
.dict-field select,
.dict-field textarea {
  min-height: 34px;
  padding: 6px 10px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.dict-field input:disabled {
  background: var(--surface-2);
  opacity: 0.7;
}

.dict-error {
  margin: 0;
  color: var(--down);
  font-size: var(--text-label);
}

.dict-form__actions {
  display: flex;
  gap: var(--space-2);
  justify-content: flex-end;
}

.dict-data {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.dict-data .dict-query {
  margin-bottom: 0;
}

@media (width <= 720px) {
  .dict-query__field {
    flex: 1 1 100%;
  }
}
</style>
