<script setup lang="ts">
import { ref } from 'vue'
import type { PayTabItem } from '../types'

/**
 * 页签容器（二期基座）。
 *
 * 只负责页签条本身：面板由页面 v-if 渲染，避免组件偷偷持有业务状态。
 * 键盘：左右箭头移动、Home/End 到两端，符合 WAI-ARIA tabs 的手风琴式简化约定。
 */
const props = withDefaults(
  defineProps<{
    items: readonly PayTabItem[]
    modelValue: string
    label?: string
    /**
     * 语义角色：
     * - `tabs`（默认）：页面级页签，`role="tablist"` + `role="tab"`。
     * - `sections`：同一实体内**分区切换**（如"按号源 / 按商户 / 机动池"），
     *   用 `radiogroup` + `radio` 表达"三选一看法"，更贴近真实语义 ——
     *   它们不是三个页面，切换不改变数据源。
     */
    variant?: 'tabs' | 'sections'
  }>(),
  {
    label: '页签'
  }
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const strip = ref<HTMLElement | null>(null)

function select(key: string): void {
  if (key !== props.modelValue) emit('update:modelValue', key)
}

function onKeydown(event: KeyboardEvent): void {
  const keys = props.items.map((item) => item.key)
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
  <div
    ref="strip"
    class="pay-tabs"
    :role="variant === 'sections' ? 'radiogroup' : 'tablist'"
    :aria-label="label"
    @keydown="onKeydown"
  >
    <button
      v-for="item in items"
      :key="item.key"
      type="button"
      :role="variant === 'sections' ? 'radio' : 'tab'"
      class="pay-tabs__tab"
      :class="{ 'is-active': item.key === modelValue }"
      :data-tab="item.key"
      :aria-selected="variant === 'sections' ? undefined : item.key === modelValue"
      :aria-checked="variant === 'sections' ? item.key === modelValue : undefined"
      :tabindex="item.key === modelValue ? 0 : -1"
      @click="select(item.key)"
    >
      <span class="pay-tabs__label">{{ item.label }}</span>
      <span v-if="typeof item.count === 'number'" class="pay-tabs__count">{{ item.count }}</span>
    </button>
  </div>
</template>

<style scoped>
/* ── 页签条：L2 凹槽 + L1 滑块（"分段控件"语言，不是标签栏） ─────────
 * 为什么不用下划线式页签：这个组件高频出现在"一个页面内切换 5 个数据域"的场景，
 * 滑块式让"当前在哪一档"由一整块底色说明，比 2px 下划线在长页里更容易被找到。
 * 激活指示器 = 白底滑块 + shadow-2 + 主色计数胶囊；三者同时到位才算激活。 */
.pay-tabs {
  display: flex;
  gap: 2px;
  align-items: stretch;
  padding: 3px;
  overflow-x: auto;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-inset);
  scrollbar-width: thin;
  overscroll-behavior-x: contain;
}

.pay-tabs__tab {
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

.pay-tabs__tab:hover {
  color: var(--ink-1);
  background: var(--nav-2);
}

/* 激活：抬到 L1（白底滑块）+ 顶沿 1px 高光 + shadow-2，形成"凸起"的物理感 */
.pay-tabs__tab.is-active {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  background: var(--surface-1);
  box-shadow:
    var(--shadow-2),
    inset 0 1px 0 var(--shadow-inset-strong);
}

/* 激活指示器：底部 2px 主色条（第二通道，色盲也能看出选中） */
.pay-tabs__tab.is-active::after {
  position: absolute;
  right: 10px;
  bottom: 2px;
  left: 10px;
  height: 2px;
  content: '';
  background: var(--accent);
  border-radius: var(--radius-pill);
}

.pay-tabs__tab:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: -1px;
}

/* 计数胶囊：激活时主色软底 + 主色字，未激活时只有灰色数字，不抢视线 */
.pay-tabs__count {
  min-width: 20px;
  padding: 0 5px;
  color: var(--ink-3);
  font-size: var(--text-micro);
  font-weight: var(--weight-semibold);
  font-variant-numeric: tabular-nums;
  line-height: 16px;
  text-align: center;
  background: var(--nav-2);
  border-radius: var(--radius-pill);
  transition:
    background-color var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out);
}

.pay-tabs__tab.is-active .pay-tabs__count {
  color: var(--accent);
  background: var(--accent-soft);
}

@media (prefers-reduced-motion: reduce) {
  .pay-tabs__tab,
  .pay-tabs__count {
    transition: none;
  }
}
</style>
