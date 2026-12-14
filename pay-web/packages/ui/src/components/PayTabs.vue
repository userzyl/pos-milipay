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
  <div ref="strip" class="pay-tabs" role="tablist" :aria-label="label" @keydown="onKeydown">
    <button
      v-for="item in items"
      :key="item.key"
      type="button"
      role="tab"
      class="pay-tabs__tab"
      :class="{ 'is-active': item.key === modelValue }"
      :data-tab="item.key"
      :aria-selected="item.key === modelValue"
      :tabindex="item.key === modelValue ? 0 : -1"
      @click="select(item.key)"
    >
      <span class="pay-tabs__label">{{ item.label }}</span>
      <span v-if="typeof item.count === 'number'" class="pay-tabs__count">{{ item.count }}</span>
    </button>
  </div>
</template>

<style scoped>
.pay-tabs {
  display: flex;
  gap: 2px;
  align-items: stretch;
  padding: 4px;
  overflow-x: auto;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
  box-shadow: inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(14px) saturate(1.3);
  scrollbar-width: thin;
}

.pay-tabs__tab {
  position: relative;
  display: inline-flex;
  flex: 0 0 auto;
  gap: 6px;
  align-items: center;
  padding: 6px 14px 7px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-body);
  white-space: nowrap;
  background: none;
  border: 0;
  border-radius: var(--radius-pill);
  cursor: pointer;
  transition:
    background-color var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out);
}

.pay-tabs__tab:hover {
  color: var(--ink-1);
  background: var(--bg);
}

.pay-tabs__tab.is-active {
  color: var(--ink-1);
  font-weight: 650;
  background: var(--bg);
  box-shadow:
    0 8px 20px var(--accent-soft),
    inset 0 1px 0 var(--glass-border);
}

.pay-tabs__tab.is-active::after {
  position: absolute;
  right: 14px;
  bottom: 3px;
  left: 14px;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
  border-radius: var(--radius-pill);
}

.pay-tabs__count {
  min-width: 18px;
  padding: 0 5px;
  color: var(--accent);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
  line-height: 18px;
  text-align: center;
  background: var(--accent-soft);
  border-radius: var(--radius-pill);
}
</style>
