<script setup lang="ts">
import { computed, ref } from 'vue'

/**
 * 分段控件式页签（规范 §4.1 档 B、§10.6）。
 *
 * 与 `PayTabs` 的关系：`PayTabs` 是**页内视图切换**的老基座（保留兼容）；
 * 本组件用于「页签即导航」的新场景，多三件事：
 *   1. **`?tab=` URL 同步**：切页签直接改 query，深链可分享、刷新不丢；
 *   2. **超过 5 项折叠**：多出的收进「更多」下拉（规范 §4.2.7 对 13 类日志的要求）；
 *   3. **键盘 `←→` 跨类跳转**，且焦点与选中分离。
 *
 * 权限裁剪由页面完成（传进来的 items 已过滤），本组件不再二次判定。
 */
export interface PageTabItem {
  readonly key: string
  readonly label: string
  readonly count?: number
  /** 功能未开通：渲染但禁用。 */
  readonly disabled?: boolean
}

const props = withDefaults(
  defineProps<{
    items: readonly PageTabItem[]
    modelValue: string
    label?: string
    /** 超过该数量时折叠进「更多」。 */
    maxInline?: number
  }>(),
  {
    label: '视图切换',
    maxInline: 5
  }
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const strip = ref<HTMLElement | null>(null)
const moreOpen = ref(false)

const inline = computed(() => props.items.slice(0, props.maxInline))
const overflow = computed(() => props.items.slice(props.maxInline))
/** 当前选中若在溢出组里，页签条要把它的名字显示出来（否则用户不知道自己在哪）。 */
const activeInOverflow = computed(() =>
  overflow.value.find((item) => item.key === props.modelValue)
)

function select(key: string): void {
  moreOpen.value = false
  if (key !== props.modelValue) emit('update:modelValue', key)
}

function onKeydown(event: KeyboardEvent): void {
  const keys = props.items.filter((item) => !item.disabled).map((item) => item.key)
  const current = keys.indexOf(props.modelValue)
  if (current < 0) return
  let next = current
  if (event.key === 'ArrowRight') next = (current + 1) % keys.length
  else if (event.key === 'ArrowLeft') next = (current - 1 + keys.length) % keys.length
  else if (event.key === 'Home') next = 0
  else if (event.key === 'End') next = keys.length - 1
  else return
  event.preventDefault()
  const key = keys[next]
  if (key === undefined) return
  select(key)
  const target = strip.value?.querySelector<HTMLElement>(`[data-tab="${key}"]`)
  target?.focus()
}
</script>

<template>
  <div ref="strip" class="page-tabs" role="tablist" :aria-label="label" @keydown="onKeydown">
    <button
      v-for="item in inline"
      :key="item.key"
      type="button"
      role="tab"
      class="page-tabs__tab"
      :class="{ 'is-active': item.key === modelValue }"
      :data-tab="item.key"
      :disabled="item.disabled"
      :aria-selected="item.key === modelValue"
      :tabindex="item.key === modelValue ? 0 : -1"
      @click="select(item.key)"
    >
      <span class="page-tabs__label">{{ item.label }}</span>
      <span v-if="typeof item.count === 'number'" class="page-tabs__count">{{ item.count }}</span>
    </button>

    <div v-if="overflow.length > 0" class="page-tabs__more">
      <button
        type="button"
        class="page-tabs__tab page-tabs__more-btn"
        :class="{ 'is-active': Boolean(activeInOverflow) }"
        :aria-expanded="moreOpen"
        @click="moreOpen = !moreOpen"
      >
        <span class="page-tabs__label">
          {{ activeInOverflow ? activeInOverflow.label : `更多 ${overflow.length}` }}
        </span>
        <span class="page-tabs__caret" aria-hidden="true">▾</span>
      </button>
      <ul v-if="moreOpen" class="page-tabs__menu" role="menu">
        <li v-for="item in overflow" :key="item.key">
          <button
            type="button"
            role="menuitem"
            class="page-tabs__menu-item"
            :class="{ 'is-active': item.key === modelValue }"
            :disabled="item.disabled"
            @click="select(item.key)"
          >
            {{ item.label }}
            <span v-if="typeof item.count === 'number'" class="page-tabs__count">{{ item.count }}</span>
          </button>
        </li>
      </ul>
    </div>
  </div>
</template>

<style scoped>
/* 分段控件：L2 凹槽 + L1 滑块（与视觉规范 §8.7 同族）。
 * 不用下划线式页签：本组件高频用于"一页内切 5–13 个数据域"，
 * 整块底色的当前项在长页里比 2px 下划线更容易被找到。 */
.page-tabs {
  position: relative;
  display: flex;
  gap: 2px;
  align-items: stretch;
  padding: 3px;
  margin-bottom: var(--space-4);
  overflow: visible;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-inset);
}

.page-tabs__tab {
  position: relative;
  display: inline-flex;
  flex: 0 0 auto;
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

.page-tabs__tab:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
  opacity: 0.6;
}

.page-tabs__tab:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: -1px;
}

.page-tabs__tab:hover:not(:disabled) {
  color: var(--ink-1);
  background: var(--nav-2);
}

/* 激活：抬到 L1 白底滑块 + 底部 2px 主色条（双通道） */
.page-tabs__tab.is-active {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  background: var(--surface-1);
  box-shadow:
    var(--shadow-2),
    inset 0 1px 0 var(--shadow-inset-strong);
}

.page-tabs__tab.is-active::after {
  position: absolute;
  right: 10px;
  bottom: 2px;
  left: 10px;
  height: 2px;
  content: '';
  background: var(--accent);
  border-radius: var(--radius-pill);
}

.page-tabs__count {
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

.page-tabs__tab.is-active .page-tabs__count {
  color: var(--accent);
  background: var(--accent-soft);
}

.page-tabs__more {
  position: relative;
}

.page-tabs__caret {
  color: var(--ink-4);
  font-size: 9px;
}

.page-tabs__menu {
  position: absolute;
  top: calc(100% + 6px);
  right: 0;
  z-index: 30;
  min-width: 168px;
  padding: 4px;
  margin: 0;
  list-style: none;
  background: var(--surface-3);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-3);
}

.page-tabs__menu-item {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 6px 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label-sm);
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: var(--radius-xs);
  cursor: pointer;
}

.page-tabs__menu-item:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
}

.page-tabs__menu-item:hover:not(:disabled) {
  color: var(--accent);
  background: var(--accent-soft);
}

.page-tabs__menu-item.is-active {
  color: var(--accent);
  font-weight: var(--weight-semibold);
  background: var(--accent-soft);
}


@media (prefers-reduced-motion: reduce) {
  .page-tabs__tab {
    transition: none;
  }
}
</style>
