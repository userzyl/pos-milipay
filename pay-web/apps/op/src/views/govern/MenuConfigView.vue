<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { CrudPage, PayDataTable, PayQueryForm, type PayTableColumn } from '@pos-web/ui'
import { session } from '@/stores/instance'
import MenusPanel from './MenusPanel.vue'
import {
  BASE_MENU_ENTRIES,
  END_LABEL,
  END_OPTIONS,
  describeChanges,
  loadAudits,
  loadClosed,
  persistAudits,
  persistClosed,
  type MenuConfigAudit,
  type MenuConfigEnd,
  type MenuConfigEntry
} from '@/stores/menu-config'

/**
 * 多端菜单配置（平台治理 → 配置与运维 → 多端菜单配置）。
 *
 * 三端（服务商 / 商户 / 直连商户）的菜单基线来自各端 app-config.ts，
 * 在这里按端勾选「开放 / 停用」，保存后写 localStorage —— 刷新仍在。
 * 权限码维度是同一份数据的另一种看法，便于核对「这个权限码挂了哪些入口」。
 *
 * 这是运行期配置而非字典演示数据：写操作必须二次确认并留痕。
 */
const auth = session().auth
const readonlyAccess = auth.readonly === true
const canWrite = auth.can('gov.menu.write') && !readonlyAccess

const mode = ref<'manage' | 'open'>('manage')
const end = ref<MenuConfigEnd>('sp')
const dimension = ref<'menu' | 'permission'>('menu')
const keyword = ref('')
const closedKeys = ref<Set<string>>(new Set())
const audits = ref<readonly MenuConfigAudit[]>([])
const notice = ref('')
const errorText = ref('')

const columns: readonly PayTableColumn[] = [
  { key: 'label', title: '菜单', dataIndex: 'label', width: 240 },
  { key: 'path', title: '路径', dataIndex: 'path', width: 210 },
  { key: 'permission', title: '权限码', dataIndex: 'permission', width: 190 },
  { key: 'open', title: '开放状态', dataIndex: 'open', width: 110 },
  { key: 'changed', title: '变更', dataIndex: 'changed', width: 90 }
]

const endEntries = computed<readonly MenuConfigEntry[]>(() =>
  BASE_MENU_ENTRIES.filter((entry) => entry.end === end.value)
)

const visibleEntries = computed<readonly MenuConfigEntry[]>(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (!kw) return endEntries.value
  return endEntries.value.filter((entry) => {
    return (
      entry.label.toLowerCase().includes(kw) ||
      (entry.permission ?? '').toLowerCase().includes(kw) ||
      (entry.path ?? '').toLowerCase().includes(kw)
    )
  })
})

interface PermissionGroup {
  readonly permission: string
  readonly label: string
  readonly entries: readonly MenuConfigEntry[]
}

const permissionGroups = computed<readonly PermissionGroup[]>(() => {
  const grouped = new Map<string, MenuConfigEntry[]>()
  for (const entry of visibleEntries.value) {
    const code = entry.permission ?? ''
    const list = grouped.get(code) ?? []
    list.push(entry)
    grouped.set(code, list)
  }
  return [...grouped.entries()].map(([code, entries]) => ({
    permission: code,
    label: code || '结构分组（无权限码）',
    entries
  }))
})

const openCount = computed(
  () => endEntries.value.filter((entry) => !closedKeys.value.has(entry.key)).length
)

const dirtyEntries = computed<readonly MenuConfigEntry[]>(() => {
  const saved = savedKeys.value
  return BASE_MENU_ENTRIES.filter((entry) => closedKeys.value.has(entry.key) !== saved.has(entry.key))
})

const savedKeys = ref<Set<string>>(new Set())

const dirtyCount = computed(() => dirtyEntries.value.length)

/** PayDataTable 的 bodyCell 槽把 record 标成 unknown，这里收窄回本页条目类型。 */
function asEntry(value: unknown): MenuConfigEntry {
  return value as MenuConfigEntry
}

function isOpen(key: string): boolean {
  return !closedKeys.value.has(key)
}

function isChanged(key: string): boolean {
  return closedKeys.value.has(key) !== savedKeys.value.has(key)
}

function switchEnd(next: MenuConfigEnd): void {
  if (end.value === next) return
  end.value = next
  keyword.value = ''
  notice.value = ''
  errorText.value = ''
}

function toggle(key: string): void {
  if (!canWrite) return
  const next = new Set(closedKeys.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  closedKeys.value = next
  notice.value = ''
}

/** 批量设置当前筛选结果：搜索后操作，避免误伤看不见的菜单。 */
function setVisible(open: boolean): void {
  if (!canWrite) return
  if (visibleEntries.value.length === 0) {
    errorText.value = '当前筛选结果为空，没有可批量操作的菜单。'
    return
  }
  const next = new Set(closedKeys.value)
  for (const entry of visibleEntries.value) {
    if (open) next.delete(entry.key)
    else next.add(entry.key)
  }
  closedKeys.value = next
  notice.value = ''
  errorText.value = ''
}

function setGroup(group: PermissionGroup, open: boolean): void {
  if (!canWrite) return
  const next = new Set(closedKeys.value)
  for (const entry of group.entries) {
    if (open) next.delete(entry.key)
    else next.add(entry.key)
  }
  closedKeys.value = next
  notice.value = ''
}

function discard(): void {
  if (dirtyCount.value === 0) {
    notice.value = '当前没有未保存的变更。'
    return
  }
  if (!window.confirm(`确认放弃 ${dirtyCount.value} 项未保存的变更？`)) return
  closedKeys.value = new Set(savedKeys.value)
  notice.value = '已放弃未保存的变更。'
  errorText.value = ''
}

function restoreDefault(): void {
  if (!window.confirm('确认把三端菜单全部恢复为默认开放？恢复后仍需点「保存配置」才会生效。')) return
  closedKeys.value = new Set()
  notice.value = '已恢复默认开放，请点「保存配置」提交。'
  errorText.value = ''
}

function save(): void {
  if (!canWrite) return
  if (dirtyCount.value === 0) {
    notice.value = '没有需要保存的变更。'
    return
  }
  const changes = describeChanges(savedKeys.value, closedKeys.value)
  const summary = changes.join('；')
  if (!window.confirm(`确认保存多端菜单配置？\n\n${summary}\n\n保存后立即生效，刷新页面仍会保留。`)) {
    return
  }
  persistClosed(closedKeys.value)
  const record: MenuConfigAudit = {
    at: new Date().toISOString(),
    operator: auth.identity?.accountName ?? '未知操作员',
    scope: END_LABEL[end.value],
    summary
  }
  const nextAudits = [record, ...audits.value].slice(0, 20)
  persistAudits(nextAudits)
  audits.value = nextAudits
  savedKeys.value = new Set(closedKeys.value)
  notice.value = `已保存并生效：${summary}`
  errorText.value = ''
}

onMounted(() => {
  const stored = loadClosed()
  savedKeys.value = stored
  closedKeys.value = new Set(stored)
  audits.value = loadAudits()
})
</script>

<template>
  <CrudPage
    title="菜单管理"
    description="维护四端菜单定义（目录 / 菜单 / 按钮、权限码、排序与启停）、角色菜单授权，并按端配置开放状态。"
  >
    <div class="menu-mode" role="tablist" aria-label="菜单配置模式">
      <button
        type="button"
        class="menu-mode__tab"
        :class="{ 'menu-mode__tab--active': mode === 'manage' }"
        role="tab"
        :aria-selected="mode === 'manage'"
        @click="mode = 'manage'"
      >
        菜单管理
      </button>
      <button
        type="button"
        class="menu-mode__tab"
        :class="{ 'menu-mode__tab--active': mode === 'open' }"
        role="tab"
        :aria-selected="mode === 'open'"
        @click="mode = 'open'"
      >
        多端开放配置
      </button>
    </div>

    <MenusPanel v-if="mode === 'manage'" />

    <section v-else class="menu-config">
      <p v-if="!canWrite" class="menu-config__readonly" role="status">
        当前账号只有查看权限，勾选与保存不可用（需要 gov.menu.write）。
      </p>

      <div class="menu-config__ends" role="tablist" aria-label="端切换">
        <button
          v-for="option in END_OPTIONS"
          :key="option.key"
          type="button"
          class="end-tab"
          :class="{ 'end-tab--active': end === option.key }"
          role="tab"
          :aria-selected="end === option.key"
          @click="switchEnd(option.key)"
        >
          {{ option.label }}
        </button>
        <span class="menu-config__counter">
          {{ END_LABEL[end] }}端共 {{ endEntries.length }} 项，开放 {{ openCount }} 项
          <template v-if="dirtyCount > 0"> · 待保存 {{ dirtyCount }} 项</template>
        </span>
      </div>

      <PayQueryForm @search="() => {}" @reset="keyword = ''">
        <label class="menu-config__search">
          <span>关键字</span>
          <input
            v-model="keyword"
            type="search"
            maxlength="64"
            placeholder="菜单名称 / 路径 / 权限码"
          />
        </label>
      </PayQueryForm>

      <div class="menu-config__toolbar">
        <div class="menu-config__dimension" role="group" aria-label="展示维度">
          <button
            type="button"
            class="link-button"
            :class="{ 'link-button--active': dimension === 'menu' }"
            @click="dimension = 'menu'"
          >
            按菜单树
          </button>
          <button
            type="button"
            class="link-button"
            :class="{ 'link-button--active': dimension === 'permission' }"
            @click="dimension = 'permission'"
          >
            按权限码
          </button>
        </div>
        <div class="menu-config__actions">
          <button type="button" class="link-button" :disabled="!canWrite" @click="setVisible(true)">
            筛选结果全部开放
          </button>
          <button type="button" class="link-button" :disabled="!canWrite" @click="setVisible(false)">
            筛选结果全部停用
          </button>
          <button type="button" class="link-button" @click="discard">放弃变更</button>
          <button type="button" class="link-button" :disabled="!canWrite" @click="restoreDefault">
            恢复默认
          </button>
          <button type="button" class="btn btn--primary" :disabled="!canWrite" @click="save">
            保存配置
          </button>
        </div>
      </div>

      <p v-if="notice" class="menu-config__notice" role="status">{{ notice }}</p>
      <p v-if="errorText" class="menu-config__error" role="alert">{{ errorText }}</p>

      <PayDataTable
        v-if="dimension === 'menu'"
        :columns="columns"
        :rows="visibleEntries"
        row-key="key"
        :total="visibleEntries.length"
        :page-size="50"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'label'">
            <span class="menu-config__label" :style="{ paddingLeft: `${asEntry(record).depth * 18}px` }">
              {{ asEntry(record).label }}
            </span>
            <span v-if="asEntry(record).depth < 2" class="menu-config__tag">
              {{ asEntry(record).depth === 0 ? '一级' : '分组' }}
            </span>
          </template>
          <template v-else-if="column.key === 'path'">
            <code v-if="asEntry(record).path" class="menu-config__code">{{ asEntry(record).path }}</code>
            <span v-else class="menu-config__muted">—</span>
          </template>
          <template v-else-if="column.key === 'permission'">
            <code v-if="asEntry(record).permission" class="menu-config__code">{{ asEntry(record).permission }}</code>
            <span v-else class="menu-config__muted">—</span>
          </template>
          <template v-else-if="column.key === 'open'">
            <label class="menu-config__switch">
              <input
                type="checkbox"
                :checked="isOpen(asEntry(record).key)"
                :disabled="!canWrite"
                :aria-label="`${asEntry(record).label} 在${END_LABEL[end]}端开放`"
                @change="toggle(asEntry(record).key)"
              />
              <span>{{ isOpen(asEntry(record).key) ? '开放' : '停用' }}</span>
            </label>
          </template>
          <template v-else-if="column.key === 'changed'">
            <span v-if="isChanged(asEntry(record).key)" class="menu-config__tag menu-config__tag--changed">
              待保存
            </span>
          </template>
        </template>
      </PayDataTable>

      <div v-else class="permission-view">
        <p v-if="permissionGroups.length === 0" class="menu-config__empty">没有符合关键字的权限码。</p>
        <section v-for="group in permissionGroups" :key="group.permission || '__none__'" class="permission-group">
          <header class="permission-group__head">
            <code class="permission-group__code">{{ group.label }}</code>
            <span class="menu-config__muted">{{ group.entries.length }} 项菜单</span>
            <button type="button" class="link-button" :disabled="!canWrite" @click="setGroup(group, true)">
              整组开放
            </button>
            <button type="button" class="link-button" :disabled="!canWrite" @click="setGroup(group, false)">
              整组停用
            </button>
          </header>
          <div class="permission-group__body">
            <label v-for="entry in group.entries" :key="entry.key" class="permission-group__row">
              <input
                type="checkbox"
                :checked="isOpen(entry.key)"
                :disabled="!canWrite"
                @change="toggle(entry.key)"
              />
              <span class="permission-group__name">{{ entry.label }}</span>
              <code v-if="entry.path" class="menu-config__code">{{ entry.path }}</code>
              <span v-if="isChanged(entry.key)" class="menu-config__tag menu-config__tag--changed">待保存</span>
            </label>
          </div>
        </section>
      </div>

      <section class="audit-view">
        <h3>变更留痕</h3>
        <p v-if="audits.length === 0" class="menu-config__empty">暂无保存记录。首次保存后会记录操作人、时间与变更摘要。</p>
        <ul v-else class="audit-view__list">
          <li v-for="(item, index) in audits" :key="`${item.at}-${index}`" class="audit-view__item">
            <time class="audit-view__time">{{ item.at }}</time>
            <strong class="audit-view__operator">{{ item.operator }}</strong>
            <span class="menu-config__tag">{{ item.scope }}</span>
            <span class="audit-view__summary">{{ item.summary }}</span>
          </li>
        </ul>
      </section>
    </section>
  </CrudPage>
</template>

<style scoped>
.menu-mode {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.menu-mode__tab {
  padding: 6px 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.menu-mode__tab--active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.menu-config {
  display: flex;
  flex-direction: column;
  gap: var(--space-3, 12px);
  padding: 16px;
  background: var(--bg);
  border-radius: var(--radius-md);
}

.menu-config__readonly {
  padding: 8px 12px;
  color: var(--warn);
  background: var(--warn-soft);
  border-radius: var(--radius-sm);
}

.menu-config__ends {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.end-tab {
  padding: 6px 14px;
  color: var(--ink-2);
  background: var(--panel-3);
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.end-tab--active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.menu-config__counter {
  margin-left: auto;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.menu-config__search {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: var(--text-label);
}

.menu-config__search input {
  min-width: 240px;
  height: 32px;
  padding: 0 10px;
  font: inherit;
  border: 1px solid var(--border-strong);
  border-radius: 8px;
}

.menu-config__toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.menu-config__dimension,
.menu-config__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.link-button {
  padding: 0;
  color: var(--accent);
  background: none;
  border: 0;
  cursor: pointer;
}

.link-button:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
}

.link-button--active {
  font-weight: 600;
  text-decoration: underline;
}

.btn {
  height: 32px;
  padding: 0 16px;
  color: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.btn--primary {
  color: #fff;
  background: var(--accent);
}

.btn:disabled {
  color: var(--ink-4);
  background: var(--panel-3);
  border-color: var(--border);
  cursor: not-allowed;
}

.menu-config__notice,
.menu-config__error {
  padding: 8px 12px;
  border-radius: var(--radius-sm);
}

.menu-config__notice {
  color: var(--ok, #1a7f37);
  background: var(--ok-soft, #eaf7ee);
}

.menu-config__error {
  color: var(--warn);
  background: var(--warn-soft);
}

.menu-config__label {
  font-weight: 500;
}

.menu-config__code {
  color: var(--ink-3);
  font-size: 12px;
}

.menu-config__muted {
  color: var(--ink-4);
}

.menu-config__tag {
  padding: 0 6px;
  margin-left: 6px;
  font-size: 11px;
  line-height: 18px;
  color: var(--ink-3);
  background: var(--panel-3);
  border-radius: var(--radius-pill);
}

.menu-config__tag--changed {
  color: var(--warn);
  background: var(--warn-soft);
}

.menu-config__switch {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  cursor: pointer;
}

.menu-config__empty {
  padding: 12px 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.permission-view {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.permission-group {
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.permission-group__head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  padding: 8px 12px;
  background: var(--panel-3);
  border-bottom: 1px solid var(--border);
}

.permission-group__code {
  font-weight: 600;
}

.permission-group__body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 320px;
  padding: 8px 12px;
  overflow: auto;
}

.permission-group__row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  font-size: var(--text-label);
}

.permission-group__name {
  min-width: 140px;
}

.audit-view {
  padding-top: 12px;
  border-top: 1px solid var(--border);
}

.audit-view h3 {
  margin: 0 0 8px;
  font-size: var(--text-section);
}

.audit-view__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.audit-view__item {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: baseline;
  padding: 6px 8px;
  font-size: var(--text-label);
  background: var(--panel-3);
  border-radius: var(--radius-sm);
}

.audit-view__time {
  color: var(--ink-4);
  font-variant-numeric: tabular-nums;
}

.audit-view__summary {
  flex: 1;
  min-width: 240px;
  color: var(--ink-2);
}

@media (width <= 960px) {
  .menu-config__toolbar {
    align-items: flex-start;
    flex-direction: column;
  }

  .menu-config__counter {
    width: 100%;
    margin-left: 0;
  }

  .menu-config__search input {
    min-width: 0;
    width: 100%;
  }
}
</style>
