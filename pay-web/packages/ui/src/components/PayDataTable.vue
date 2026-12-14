<script setup lang="ts">
import { computed } from 'vue'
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
  }>(),
  {
    actionColumnKey: 'actions',
    state: 'ready',
    loading: false,
    errorText: '',
    emptyText: '',
    total: undefined,
    page: 1,
    pageSize: 20,
    readonly: false,
    emptyArt: false,
    selectedKey: null,
    emptyScene: PAY_EMPTY_SCENE_DEFAULT_LIST
  }
)

const emit = defineEmits<{
  retry: []
  'page-change': [page: number, pageSize: number]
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
 * 总条数：未显式传入时按当前页行数兜底。
 *
 * 为什么不能默认 0：`total` 是可选 prop，而调用方很容易忘传——
 * 一旦忘记，页脚就显示"共 0 条"同时表格里有数据，这是最刺眼的矛盾。
 * 兜底成 `rows.length` 后，即使调用方漏传，显示的也是"本页有几条"这一真实事实。
 * 服务端分页场景仍应显式传 `total`（那才是全量条数）。
 */
const effectiveTotal = computed(() => props.total ?? props.rows.length)

const showPager = computed(() => effectiveTotal.value > props.pageSize)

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
  emit('page-change', nextPage, nextPageSize)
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
      <div class="pay-data-table__scroll">
        <table class="pay-data-table__table">
          <thead>
            <tr>
              <th
                v-for="column in columns"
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
            <tr
              v-for="(row, index) in rows"
              :key="rowKeyOf(row, index)"
              :class="{
                'is-selected': selectedKey !== null && rowKeyOf(row, index) === selectedKey
              }"
            >
              <td
                v-for="column in columns"
                :key="column.key"
                :class="['pay-data-table__cell', alignClass(column)]"
              >
                <slot
                  v-if="$slots.actions && column.key === actionColumnKey"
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
        :page="page"
        :page-size="pageSize"
        :show-pager="showPager"
        @change="onPageChange($event, pageSize)"
      />
    </template>
  </section>
</template>

<style scoped>
.pay-data-table {
  overflow: hidden;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--glass-shadow),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.35);
}

.pay-data-table__readonly {
  padding: var(--space-2) var(--space-4);
  color: var(--warn);
  font-size: var(--text-label);
  background: var(--warn-soft);
  border-bottom: 1px solid var(--warn-border);
}

.pay-data-table__scroll {
  overflow-x: auto;
}

.pay-data-table__table {
  width: 100%;
  font-size: var(--text-body);
  border-collapse: collapse;
}

.pay-data-table__table th,
.pay-data-table__table td {
  padding: 0 14px;
  text-align: left;
  border-bottom: 1px solid var(--border);
}

.pay-data-table__table th {
  position: sticky;
  top: 0;
  z-index: 1;
  height: 42px;
  color: var(--ink-3);
  font-weight: 600;
  font-size: var(--text-label);
  letter-spacing: 0.04em;
  white-space: nowrap;
  background: var(--panel-2);
  border-bottom: 1px solid var(--border-strong);
  backdrop-filter: blur(12px);
}

.pay-data-table__table td {
  height: var(--density-row, 44px);
  color: var(--ink-1);
  background: transparent;
}

.pay-data-table__table tbody tr {
  transition:
    background-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out);
}

/* 行悬浮：主色微染 + 首列 2px 渐变亮条，四端自动跟随 */
.pay-data-table__table tbody tr:hover td {
  background: var(--row-hover, var(--panel-2));
}

.pay-data-table__table tbody tr:last-child td {
  border-bottom: 0;
}

/* 选中行：底色 + 首列左侧 3px 主色条，双通道（色盲可达）。
 * 只给首列画条，避免每格都有一条竖线把表格切碎。 */
.pay-data-table__table tbody tr.is-selected td {
  background: var(--row-selected, var(--accent-soft));
}

.pay-data-table__table tbody tr.is-selected td:first-child {
  position: relative;
}

.pay-data-table__table tbody tr.is-selected td:first-child::before {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 3px;
  content: '';
  background: var(--accent);
}

/* 行悬浮时首列 2px 亮条：与选中态并存，不改变背景层级 */
.pay-data-table__table tbody tr:hover td:first-child {
  box-shadow: inset 2px 0 0 var(--accent);
}

.pay-data-table__table .is-align-right {
  font-variant-numeric: tabular-nums;
  text-align: right;
}

.pay-data-table__table .is-align-center {
  text-align: center;
}

.pay-data-table__prev:hover:not(:disabled),
.pay-data-table__next:hover:not(:disabled) {
  color: var(--accent);
  border-color: var(--accent);
}
</style>
