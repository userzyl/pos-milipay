<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { PAY_EMPTY_SCENE_DEFAULT_LIST } from '../state-text'
import type { EmptyScene } from '../state-text'
import PayPageState from './PayPageState.vue'
import PayTablePager from './PayTablePager.vue'
import type { PayPageStateValue, PayTableColumn } from '../types'

/**
 * 列表基座（F11 §4.1、§6.3）。
 *
 * 五态由本组件统一渲染；页面只负责列定义、行数据与分页事件。
 * 表格使用原生语义 table（thead/th scope），不手写 div 表格；
 * 不引入组件库 Table 以守住 F10 §5.3 体积预算。
 *
 * 视觉：表头吸顶 + 行悬浮 + 数字等宽右对齐，是后台"贵"与"廉价"的分界。
 */
/**
 * 空态兜底：默认不写死任何文案，改由 `emptyScene` 决定（默认 `filtered`）。
 *
 * 这样页面传 `emptyScene` 时标题与说明会一起跟着变；若把 `emptyText` 的默认值写成
 * 固定字符串，它会遮住场景选择器，导致"传了 emptyScene 却没生效"。
 * 需要逐字自定义时传 `emptyText` 覆盖说明即可。
 */
const props = withDefaults(
  defineProps<{
    columns: readonly PayTableColumn[]
    rows: readonly unknown[]
    rowKey: string
    actionColumnKey?: string
    state?: PayPageStateValue | 'ready'
    loading?: boolean
    errorText?: string
    /** 覆盖空态说明；不传则用 `emptyScene` 场景的说明。 */
    emptyText?: string
    total?: number
    page?: number
    pageSize?: number
    readonly?: boolean
    /** 空态配线稿；用于整页只有一张表的场景，默认关。 */
    emptyArt?: boolean
    /** 当前选中行的 rowKey 值；不传则不做选中态（列表页默认不选中）。 */
    selectedKey?: string | null
    /**
     * 空态成因。默认 `filtered`（列表空态最常见成因：筛选把结果排除了）。
     * 页面知道更准确的成因时（"今日无交易"→`noData`、"尚未开通"→`notOpened`）传此值即可。
     */
    emptyScene?: EmptyScene
    /**
     * 内置关键字搜索框（默认开）。
     * 列表页若已有 `PayQueryForm` 等查询区，传 `false` 避免出现两个搜索框；
     * 未接查询区的页面靠它获得"关键字过滤 + 分页"能力，无需逐页重复造轮子。
     */
    searchable?: boolean
    /** 是否显示最左侧「序号」列（按分页连续编号：第 2 页从 6 开始）。默认开。 */
    showIndex?: boolean
  }>(),
  {
    actionColumnKey: 'actions',
    state: 'ready',
    loading: false,
    errorText: '',
    emptyText: '',
    total: undefined,
    page: 1,
    pageSize: 5,
    readonly: false,
    emptyArt: false,
    selectedKey: null,
    emptyScene: PAY_EMPTY_SCENE_DEFAULT_LIST,
    searchable: true,
    showIndex: true
  }
)

/**
 * 视口宽度（响应式表格的基础）。
 *
 * ## 为什么按 `priority` 隐藏列，而不是让整表横向滚动
 *
 * 横向滚动在后台表格里是最差的降级：用户看不到"没滚到的列"，于是不知道有那一列，
 * 更不会去滚。而 `priority` 本来就是页面作者声明的"先看什么"，
 * 按它逐级裁列，等于在窄屏上**主动**替用户排序，而不是把选择权藏起来。
 *
 * 分级（对齐需求 §响应式）：
 *   - ≥1200：全列
 *   - 1024–1199：保留 priority ≤ 2（隐掉 3）
 *   - 768–1023：保留 priority ≤ 1，同时开启横向滚动兜底
 *   - <768：改为卡片化行（不再用表格），彻底避免横向滚
 */
const viewportWidth = ref(typeof window === 'undefined' ? 1440 : window.innerWidth)
/** 页面里若已有标准查询区（PayQueryForm），内置搜索框自动让位，避免两个搜索框。 */
const hasPageQueryForm = ref(false)
function onViewportResize(): void {
  viewportWidth.value = window.innerWidth
}
onMounted(() => {
  window.addEventListener('resize', onViewportResize, { passive: true })
  hasPageQueryForm.value = Boolean(document.querySelector('.pay-query-form'))
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onViewportResize)
})

/** 按视口裁列。`actionColumnKey` 列（操作）永远保留——没有它整张表不可用。 */
const visibleColumns = computed<readonly PayTableColumn[]>(() => {
  const width = viewportWidth.value
  const base = props.showIndex ? [indexColumn, ...props.columns] : props.columns
  if (width >= 1200) return base
  const maxPriority = width >= 1024 ? 2 : 1
  const filtered = base.filter(
    (column) => column.key === props.actionColumnKey || (column.priority ?? 2) <= maxPriority
  )
  // 兜底：列都没声明 priority 时，窄屏会只剩「操作」一列，整张表不可读——此时回退为全部列。
  const hasDataColumn = filtered.some((column) => column.key !== props.actionColumnKey)
  return hasDataColumn ? filtered : base
})

/** <768 用卡片化行（每条记录一张小卡），不做横向滚动。 */
const isCardMode = computed(() => viewportWidth.value < 768)

/**
 * 卡片模式下每行展示的字段：优先取 priority 1 的列，最多 4 个
 * （主值 + 最多 3 个辅助），其余交给"操作"区。
 */
const cardColumns = computed<readonly PayTableColumn[]>(() => {
  const usable = props.columns.filter((column) => column.key !== props.actionColumnKey)
  const sorted = [...usable].sort((a, b) => (a.priority ?? 2) - (b.priority ?? 2))
  return sorted.slice(0, 4)
})

const emit = defineEmits<{
  retry: []
  'page-change': [page: number, pageSize: number]
  /** 行内编辑保存（规范 §10.5）：只在设了 `inlineEdit` 的列上触发。 */
  'inline-save': [rowKey: string, field: string, value: unknown]
  /** 打开行（区分"打开行"与"点击某个动作按钮"）。 */
  'row-open': [rowKey: string]
  /** 可下钻列被点击。 */
  'cell-link': [rowKey: string, path: string]
}>()

const effectiveState = computed<PayPageStateValue | 'ready'>(() => {
  if (props.loading) return 'loading'
  if (props.state !== 'ready') return props.state
  return props.rows.length === 0 ? 'empty' : 'ready'
})

const panelState = computed<PayPageStateValue>(() =>
  effectiveState.value === 'ready' ? 'empty' : effectiveState.value
)

const showTable = computed(
  () => effectiveState.value === 'ready' || effectiveState.value === 'readonly'
)
const isReadonly = computed(() => props.readonly || effectiveState.value === 'readonly')
/**
 * 总条数：未显式传入时按当前（过滤后的）行数兜底，并启用内置分页。
 *
 * 两种分页模式：
 * 1. **服务端分页**：调用方传了 `total`（当前页只是全量的一页），分页事件交回页面处理；
 * 2. **内置分页**（未传 `total`）：组件按 `pageSize` 对行切片渲染并维护页码，
 *    保证任何列表都不会一次性把几百行全渲染出来（用户要求：分页分段加载）。
 */
const keyword = ref('')
const internalPage = ref(1)
/** 内置分页的每页条数（5–10），由页脚切换；默认跟随 prop（10）。 */
const internalPageSize = ref(props.pageSize)
/**
 * 是否外部（服务端）分页：只有“父级只给了当前页这一小页（行数 ≤ 页大小）且总数更大”才成立。
 * 常见误用是页面把本地全量数组的 `rows.length` 当 `:total` 传进来——此时行数会大于一页，
 * 必须由表格自己切片分页，不能用“外部分页”放行把 40 行一次性画出来。
 */
const externalPaging = computed(
  () =>
    props.total !== undefined &&
    props.rows.length <= props.pageSize &&
    props.total > props.rows.length
)
const activePageSize = computed(() =>
  externalPaging.value ? props.pageSize : internalPageSize.value
)

function matchesKeyword(row: unknown): boolean {
  const q = keyword.value.trim().toLowerCase()
  if (!q) return true
  if (!isRecord(row)) return false
  for (const column of props.columns) {
    const value = row[column.dataIndex ?? column.key]
    if (value === null || value === undefined) continue
    if (String(value).toLowerCase().includes(q)) return true
  }
  return false
}

const filteredRows = computed<readonly unknown[]>(() => {
  if (!props.searchable || !keyword.value.trim()) return props.rows
  return props.rows.filter(matchesKeyword)
})

const effectiveTotal = computed(() =>
  externalPaging.value ? (props.total ?? 0) : filteredRows.value.length
)

const currentPage = computed(() => (externalPaging.value ? props.page : internalPage.value))

/** 序号起始偏移：跨页连续编号（第 1 页 1..5，第 2 页 6..10）。 */
const pageOffset = computed(() => Math.max(0, currentPage.value - 1) * activePageSize.value)
const indexColumn: PayTableColumn = {
  key: '__index',
  title: '序号',
  dataIndex: '__index',
  width: 72,
  align: 'center',
  priority: 1
}

const pagedRows = computed<readonly unknown[]>(() => {
  if (externalPaging.value) return filteredRows.value
  const start = (internalPage.value - 1) * activePageSize.value
  return filteredRows.value.slice(start, start + activePageSize.value)
})

/** 分页条常显：即使只有 1 条也展示「共 N 条 / 5·10 条每页 / 上一页·下一页」。 */
const showPager = computed(() => true)

const showToolbar = computed(
  () =>
    props.searchable &&
    !hasPageQueryForm.value &&
    !props.loading &&
    (props.rows.length > 0 || keyword.value.trim() !== '')
)

watch(keyword, () => {
  internalPage.value = 1
})

watch(
  () => props.pageSize,
  (next) => {
    internalPageSize.value = next
  }
)

watch(
  () => props.rows,
  () => {
    const maxPage = Math.max(1, Math.ceil(filteredRows.value.length / activePageSize.value))
    if (internalPage.value > maxPage) internalPage.value = maxPage
  }
)

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

function asRecord(row: unknown): Record<string, unknown> {
  return isRecord(row) ? row : {}
}

function cellText(row: unknown, column: PayTableColumn): string {
  if (!isRecord(row)) return '—'
  const value = row[column.dataIndex ?? column.key]
  return value === null || value === undefined || value === '' ? '—' : String(value)
}

function rowKeyOf(row: unknown, index: number): string {
  if (!isRecord(row)) return String(index)
  const value = row[props.rowKey]
  return value === null || value === undefined ? String(index) : String(value)
}

function alignClass(column: PayTableColumn): string {
  return column.align === 'right'
    ? 'is-align-right'
    : column.align === 'center'
      ? 'is-align-center'
      : ''
}

function onPageChange(nextPage: number, nextPageSize: number): void {
  const size = Math.min(10, Math.max(5, nextPageSize || activePageSize.value))
  if (!externalPaging.value) {
    internalPageSize.value = size
    internalPage.value = size === activePageSize.value ? nextPage : 1
  }
  emit('page-change', nextPage, size)
}

/** 可下钻列：拿到目标路径后交给页面决定跳转（表格不 import router）。 */
function onCellLink(row: unknown, index: number, column: PayTableColumn): void {
  if (!column.linkTo) return
  const path = column.linkTo(row)
  if (!path) return
  emit('cell-link', rowKeyOf(row, index), path)
  emit('row-open', rowKeyOf(row, index))
}
</script>

<template>
  <section class="pay-data-table" :data-state="effectiveState">
    <PayPageState
      v-if="!showTable"
      :state="panelState"
      surface="plain"
      :art="emptyArt"
      :empty-scene="emptyScene"
      :description="effectiveState === 'error' ? errorText : emptyText"
      @retry="emit('retry')"
    />
    <template v-else>
      <div v-if="isReadonly" class="pay-data-table__readonly">只读浏览：当前会话无写权限</div>

      <div v-if="showToolbar" class="pay-data-table__toolbar">
        <label class="pay-data-table__search">
          <span class="pay-data-table__search-label">搜索</span>
          <input
            v-model="keyword"
            type="search"
            class="pay-data-table__search-input"
            placeholder="输入关键字筛选当前列表"
            aria-label="搜索当前列表"
          />
        </label>
        <span v-if="keyword.trim()" class="pay-data-table__search-meta">
          匹配 {{ filteredRows.length }} 条 / 全部 {{ rows.length }} 条
        </span>
      </div>

      <!--
        卡片模式（<768）：每条记录一张小卡，主值放大 + 最多 3 个辅助字段 + 行内动作。
        为什么不用"表格 + 横向滚动"：手机上滚表格要精确按住才能横向滑，
        而且列被切掉时用户不知道还有别的列。卡片把一条记录完整装进一屏宽。
      -->
      <ul v-if="isCardMode" class="pay-data-table__cards">
        <li v-for="(row, index) in pagedRows" :key="rowKeyOf(row, index)" class="pay-data-table__card">
          <span class="pay-data-table__card-index">序号 {{ pageOffset + index + 1 }}</span>
          <div
            v-for="(column, columnIndex) in cardColumns"
            :key="column.key"
            class="pay-data-table__card-field"
            :class="{ 'is-primary': columnIndex === 0 }"
          >
            <span class="pay-data-table__card-label">{{ column.title }}</span>
            <span class="pay-data-table__card-value">
              <slot
                v-if="$slots.bodyCell"
                name="bodyCell"
                :column="column"
                :record="asRecord(row)"
                :index="index"
              >
                {{ cellText(row, column) }}
              </slot>
              <template v-else>{{ cellText(row, column) }}</template>
            </span>
          </div>
          <div v-if="$slots.actions" class="pay-data-table__card-actions">
            <slot name="actions" :record="asRecord(row)" :index="index" />
          </div>
        </li>
      </ul>

      <div v-else class="pay-data-table__scroll">
        <table class="pay-data-table__table">
          <thead>
            <tr>
              <th
                v-for="column in visibleColumns"
                :key="column.key"
                scope="col"
                :style="column.width ? { width: `${column.width}px` } : undefined"
                :class="alignClass(column)"
              >
                {{ column.title }}
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="pagedRows.length === 0">
              <td :colspan="visibleColumns.length" class="pay-data-table__nomatch">
                没有匹配「{{ keyword.trim() }}」的记录，可清空关键字重试。
              </td>
            </tr>
            <tr
              v-for="(row, index) in pagedRows"
              :key="rowKeyOf(row, index)"
              :class="{
                'is-selected': selectedKey !== null && rowKeyOf(row, index) === selectedKey
              }"
            >
              <td
                v-for="column in visibleColumns"
                :key="column.key"
                :class="['pay-data-table__cell', alignClass(column), { 'is-index': column.key === '__index' }]"
              >
                <template v-if="column.key === '__index'">{{ pageOffset + index + 1 }}</template>
                <button
                  v-else-if="column.linkTo && cellText(row, column) !== '—' && !$slots.bodyCell"
                  type="button"
                  class="link-button"
                  @click="onCellLink(row, index, column)"
                >
                  {{ cellText(row, column) }}
                </button>
                <slot
                  v-else-if="$slots.actions && column.key === actionColumnKey"
                  name="actions"
                  :column="column"
                  :record="asRecord(row)"
                  :index="index"
                />
                <slot
                  v-else-if="$slots.bodyCell"
                  name="bodyCell"
                  :column="column"
                  :record="asRecord(row)"
                  :index="index"
                  :text="cellText(row, column)"
                >
                  {{ cellText(row, column) }}
                </slot>
                <template v-else>{{ cellText(row, column) }}</template>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <PayTablePager
        :total="effectiveTotal"
        :page="currentPage"
        :page-size="activePageSize"
        :show-pager="showPager"
        @change="onPageChange"
      />
    </template>
  </section>
</template>

<style scoped>
/* ── 容器：L1 实底 + 1px 细线 + shadow-1。
 * 表格刻意不用玻璃：半透底会让 20 行的斑马纹与数字糊成一片，扫读成本陡增。
 * 层次靠「表头 L2 凹陷 + 行间 1px 细线」，不靠背景色块。 */
.pay-data-table {
  overflow: hidden;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

.pay-data-table[data-state='readonly'] {
  border-color: var(--warn-border);
}

.pay-data-table__readonly {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-2) var(--space-4);
  color: var(--warn);
  font-size: var(--text-label-sm);
  font-weight: var(--weight-medium);
  background: var(--warn-soft);
  border-bottom: 1px solid var(--warn-border);
}

.pay-data-table__cell.is-index {
  color: var(--ink-3);
  font-variant-numeric: tabular-nums;
}

.pay-data-table__card-index {
  display: inline-block;
  margin-bottom: 4px;
  color: var(--ink-4);
  font-size: var(--text-caption);
}

.pay-data-table__toolbar {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  padding: 10px 16px;
  background: var(--surface-2);
  border-bottom: 1px solid var(--border);
}

.pay-data-table__search {
  display: flex;
  flex: 1;
  gap: 8px;
  align-items: center;
  max-width: 420px;
}

.pay-data-table__search-label {
  color: var(--ink-3);
  font-size: var(--text-caption);
  white-space: nowrap;
}

.pay-data-table__search-input {
  flex: 1;
  height: 32px;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  outline: none;
}

.pay-data-table__search-input:focus-visible {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--focus-ring);
}

.pay-data-table__search-meta {
  color: var(--ink-3);
  font-size: var(--text-caption);
  white-space: nowrap;
}

.pay-data-table__nomatch {
  padding: 24px 16px;
  color: var(--ink-3);
  font-size: var(--text-label);
  text-align: center;
}

/* 双通道之一：文字前一枚 6px 实心点（色盲也能认出这是"受限"提示） */
.pay-data-table__readonly::before {
  flex: 0 0 auto;
  width: 6px;
  height: 6px;
  content: '';
  background: currentcolor;
  border-radius: 50%;
}

.pay-data-table__scroll {
  overflow-x: auto;
  overscroll-behavior-x: contain;
}

.pay-data-table__table {
  width: 100%;
  font-size: var(--text-body);
  font-variant-numeric: tabular-nums;
  border-collapse: collapse;
}

.pay-data-table__table th,
.pay-data-table__table td {
  padding: 0 14px;
  text-align: left;
  border-bottom: 1px solid var(--row-line);
}

/* 表头：专用表面 + 专用底线。
 * 浅色下 --surface-head 比卡片稍暗（凹陷）；深色下它比卡片**更亮**（#1c2740 vs
 * #0f1626，亮度比 2.54×）—— 深色的"凹陷"读起来是"更暗"，若表头也用凹陷色，
 * 它会和 20 行数据同层，滚动时完全失去定位（诊断 §2.5 实测：深色下 8% 描边
 * 只有 1.12 对比，等于看不见）。
 * 高度 40px 比行矮 8px，形成"表头帽子"；sticky 时不透出滚动行。 */
.pay-data-table__table th {
  position: sticky;
  top: 0;
  z-index: 1;
  height: 40px;
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.03em;
  white-space: nowrap;
  background: var(--surface-head);
  border-bottom: 1px solid var(--border-head);
  box-shadow: var(--shadow-inset);
}

.pay-data-table__table td {
  height: var(--density-row, 48px);
  color: var(--ink-1);
  background: transparent;
}

.pay-data-table__table tbody tr {
  transition:
    background-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out);
}

/* 最后一行去掉底线：避免与容器下边框形成 2px 双线 */
.pay-data-table__table tbody tr:last-child td {
  border-bottom: 0;
}

/* 首列钉住 2px 透明内阴影位：hover / selected 只改颜色，不产生宽度跳变 */
.pay-data-table__table tbody tr td:first-child {
  box-shadow: inset 2px 0 0 transparent;
  transition: box-shadow var(--dur-fast) var(--ease-out);
}

/* 行悬浮：4% 主色微染（四端自动跟随） */
.pay-data-table__table tbody tr:hover td {
  background: var(--row-hover, var(--surface-2));
}

/* 选中行：底色 + 首列 3px 主色条，双通道（色盲可达）。
 * 只给首列画条，避免每格一条竖线把表格切碎。 */
.pay-data-table__table tbody tr.is-selected td {
  background: var(--row-selected, var(--accent-soft));
}

.pay-data-table__table tbody tr:hover td:first-child {
  box-shadow: inset 2px 0 0 var(--accent);
}

.pay-data-table__table tbody tr.is-selected td:first-child {
  position: relative;
  box-shadow: inset 3px 0 0 var(--accent);
}

/* 数字列：等宽 + 右对齐 + 稍重字重。这是支付后台"贵"与"廉价"的分界线 */
.pay-data-table__table .is-align-right {
  font-variant-numeric: tabular-nums;
  font-weight: var(--weight-medium);
  text-align: right;
  letter-spacing: var(--tracking-tight);
}

.pay-data-table__table .is-align-center {
  text-align: center;
}

/* 行内操作链：与主操作拉开权重，hover 才出现下划线 */
.pay-data-table__table :deep(.link-button) {
  white-space: nowrap;
}

/* 空/错/无权限态直接嵌在容器内，去掉组件自带的二次描边 */
.pay-data-table[data-state='empty'] :deep(.pay-page-state),
.pay-data-table[data-state='error'] :deep(.pay-page-state),
.pay-data-table[data-state='forbidden'] :deep(.pay-page-state),
.pay-data-table[data-state='loading'] :deep(.pay-page-state) {
  min-height: 280px;
}

@media (prefers-reduced-motion: reduce) {
  .pay-data-table__table tbody tr,
  .pay-data-table__table tbody tr td:first-child {
    transition: none;
  }
}

/* ── 卡片模式（<768）：一条记录一张小卡 ───────────────────────────────
 * 只在 `isCardMode` 时渲染，此处样式与表格互斥，不会同时出现。
 * 视觉与卡片体系一致（L1 表面 + 1px 线 + shadow-1），不加新语言。 */
.pay-data-table__cards {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: 0;
  margin: 0;
  list-style: none;
}

/* 卡片之间的项目符号必须清掉：<li> 默认是 list-item，
 * 只写 `list-style: none` 在部分浏览器/重置样式下仍会露出圆点（实测出现过）。 */
.pay-data-table__cards > .pay-data-table__card::marker {
  content: '';
}

.pay-data-table__card {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: var(--space-2);
  padding: var(--space-3);
  list-style: none;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

/*
 * 字段行：**标签与值左右分列**（grid: auto 1fr）。
 *
 * 为什么不是上下堆叠：375px 上上下堆叠会让每张卡高到要滚半屏，
 * 而标签(12px)与值(13px)上下排时"渠道编码"和"WXPAY"视觉权重相同，
 * 读者要靠猜才能分出哪个是名字。左右分列后，视线只需横向扫一列值。
 */
.pay-data-table__card-field {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: auto minmax(0, 1fr);
  align-items: baseline;
  min-width: 0;
}

/* 主值行（通常是单号/名称）：独占整行，值放大加粗，作为"这一条是什么" */
.pay-data-table__card-field.is-primary {
  grid-template-columns: minmax(0, 1fr);
  gap: 2px;
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--border);
}

.pay-data-table__card-label {
  color: var(--ink-3);
  font-size: 12px;
  letter-spacing: 0.02em;
  white-space: nowrap;
}

.pay-data-table__card-value {
  overflow-wrap: anywhere;
  color: var(--ink-1);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

/* 主值：15px / 600。卡片模式下它就是"这一条记录叫什么"，
 * 必须一档大于其余字段（13px / 常规），否则扫读时找不到行首。 */
.pay-data-table__card-field.is-primary .pay-data-table__card-value {
  color: var(--ink-1);
  font-weight: 600;
  font-size: 15px;
}

/* 卡片底部的行内动作：横排、右对齐，与表格的操作列位置一致 */
.pay-data-table__card-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  grid-column: 1 / -1;
  align-items: center;
  justify-content: flex-end;
  padding-top: var(--space-2);
  border-top: 1px solid var(--border);
}

@media (width <= 1023px) {
  /* 横向滚动兜底（768–1023）：滚动条常显，别让人猜"能不能滑" */
  .pay-data-table__scroll {
    padding-bottom: var(--space-1);
    scrollbar-width: thin;
  }
}
</style>
