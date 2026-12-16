<script setup lang="ts">
/**
 * 分段控件（视图分区，不是页签）。
 *
 * ## 与 `PayTabs` / `PageTabs` 的区别（三者用途不同，不要混用）
 *
 * | 组件 | 语义 | 用途 | ARIA |
 * |---|---|---|---|
 * | `PageTabs` | 页签 | 页面级视图切换，写 URL | `tablist` / `tab` |
 * | `PayTabs` | 页签基座 | 二期遗留的页内切换 | `tablist` / `tab` |
 * | **`SegmentedControl`** | **分区** | **同一份数据的几种看法** | `radiogroup` / `radio` |
 *
 * 典型场景：「按号源 / 按商户 / 机动池」——三者共用同一份分配快照，
 * 切换不改变数据源，也不是三个页面。用 `tablist` 会让人以为能深链到"按商户"，
 * 用 `radio` 才准确表达"三选一看法"。
 *
 * 键盘：左右箭头移动并按 WAI-ARIA radiogroup 约定**立即切换**（不是先移动焦点再确认）。
 */
export interface SegmentedItem {
  readonly key: string
  readonly label: string
  /** 右上角小计数（可选）。 */
  readonly count?: number
}

const props = withDefaults(
  defineProps<{
    items: readonly SegmentedItem[]
    modelValue: string
    label: string
    /** 紧凑高度 28px（嵌在工具条里时用）。 */
    dense?: boolean
  }>(),
  { dense: false }
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

function select(key: string): void {
  if (key !== props.modelValue) emit('update:modelValue', key)
}

function onKeydown(event: KeyboardEvent): void {
  const keys = props.items.map((item) => item.key)
  const current = keys.indexOf(props.modelValue)
  if (current < 0) return
  let next = current
  if (event.key === 'ArrowRight' || event.key === 'ArrowDown') {
    next = (current + 1) % keys.length
  } else if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') {
    next = (current - 1 + keys.length) % keys.length
  } else if (event.key === 'Home') {
    next = 0
  } else if (event.key === 'End') {
    next = keys.length - 1
  } else {
    return
  }
  event.preventDefault()
  const key = keys[next]
  if (key !== undefined) select(key)
}
</script>

<template>
  <div
    class="segmented-control"
    :class="{ 'is-dense': dense }"
    role="radiogroup"
    :aria-label="label"
    @keydown="onKeydown"
  >
    <button
      v-for="item in items"
      :key="item.key"
      type="button"
      role="radio"
      class="segmented-control__item"
      :class="{ 'is-active': item.key === modelValue }"
      :aria-checked="item.key === modelValue"
      :tabindex="item.key === modelValue ? 0 : -1"
      @click="select(item.key)"
    >
      <span class="segmented-control__label">{{ item.label }}</span>
      <span v-if="typeof item.count === 'number'" class="segmented-control__count">
        {{ item.count }}
      </span>
    </button>
  </div>
</template>

<style scoped>
/* L2 凹槽 + L1 滑块：与 PageTabs 同一视觉族，但语义是"分区" */
.segmented-control {
  display: inline-flex;
  gap: 2px;
  align-items: stretch;
  padding: 3px;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-inset);
}

.segmented-control.is-dense {
  padding: 2px;
}

.segmented-control__item {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  height: 32px;
  padding: 0 var(--space-3);
  color: var(--ink-3);
  font-family: inherit;
  font-weight: var(--weight-medium);
  font-size: var(--text-body-sm);
  white-space: nowrap;
  background: none;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    background-color var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out);
}

.segmented-control__item:hover {
  color: var(--ink-1);
  background: var(--nav-2);
}

.segmented-control__item:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: -1px;
}

.segmented-control__item.is-active {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  background: var(--surface-1);
  box-shadow:
    var(--shadow-2),
    inset 0 1px 0 var(--shadow-inset-strong);
}

.segmented-control.is-dense .segmented-control__item {
  height: 26px;
  padding: 0 10px;
  font-size: var(--text-label-sm);
}

.segmented-control__count {
  min-width: 18px;
  padding: 0 5px;
  color: var(--ink-3);
  font-size: var(--text-micro);
  font-weight: var(--weight-semibold);
  font-variant-numeric: tabular-nums;
  line-height: 16px;
  text-align: center;
  background: var(--nav-2);
  border-radius: var(--radius-pill);
}

.segmented-control__item.is-active .segmented-control__count {
  color: var(--accent);
  background: var(--accent-soft);
}

@media (prefers-reduced-motion: reduce) {
  .segmented-control__item {
    transition: none;
  }
}
</style>
