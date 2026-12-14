<script setup lang="ts">
import { computed } from 'vue'
import type { PayBarItem } from '../types'

/**
 * 横向条形组（零依赖）。
 *
 * 宽度按 `max` 归一；不传 `max` 时取同组最大值。值本身原样显示，
 * 不在组件内做单位换算或金额格式化。
 */
const props = withDefaults(
  defineProps<{
    items: readonly PayBarItem[]
    label?: string
    emptyText?: string
    unit?: string
  }>(),
  {
    label: '',
    emptyText: '暂无数据',
    unit: ''
  }
)

const TONE_COLOR: Readonly<Record<string, string>> = {
  up: 'var(--chart-1)',
  down: 'var(--down)',
  warn: 'var(--warn)',
  neutral: 'var(--chart-2)'
}

const ceiling = computed(() => {
  const explicit = props.items
    .map((item) => item.max)
    .filter((value): value is number => typeof value === 'number' && value > 0)
  if (explicit.length > 0) return Math.max(...explicit)
  return Math.max(0, ...props.items.map((item) => (Number.isFinite(item.value) ? item.value : 0)))
})

const rows = computed(() =>
  props.items.map((item) => ({
    ...item,
    percent: ceiling.value > 0 ? Math.min(100, Math.round((item.value / ceiling.value) * 100)) : 0,
    color: TONE_COLOR[item.tone ?? 'neutral'] ?? TONE_COLOR['neutral']
  }))
)
</script>

<template>
  <div class="pay-bars" :aria-label="label || undefined">
    <ul v-if="items.length > 0" class="pay-bars__list">
      <li v-for="row in rows" :key="row.label" class="pay-bars__row">
        <span class="pay-bars__label">{{ row.label }}</span>
        <span class="pay-bars__track" aria-hidden="true">
          <span
            class="pay-bars__fill"
            :style="{ width: `${row.percent}%`, background: row.color }"
          />
        </span>
        <span class="pay-bars__value tabular">{{ row.value }}{{ unit }}</span>
        <span v-if="row.hint" class="pay-bars__hint">{{ row.hint }}</span>
      </li>
    </ul>
    <p v-else class="pay-bars__empty">{{ emptyText }}</p>
  </div>
</template>

<style scoped>
.pay-bars__list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-bars__row {
  display: grid;
  grid-template-columns: 96px minmax(80px, 1fr) auto;
  gap: 10px;
  align-items: center;
}

.pay-bars__label {
  overflow: hidden;
  color: var(--ink-2);
  font-size: var(--text-label);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-bars__track {
  display: block;
  height: 8px;
  overflow: hidden;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.pay-bars__fill {
  display: block;
  height: 100%;
  border-radius: var(--radius-pill);
  transition: width var(--dur-3) var(--ease-out);
}

.pay-bars__value {
  min-width: 3em;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label);
  text-align: right;
}

.pay-bars__hint {
  grid-column: 2 / -1;
  color: var(--ink-3);
  font-size: 11px;
}

.pay-bars__empty {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

@media (width <= 720px) {
  .pay-bars__row {
    grid-template-columns: 76px minmax(60px, 1fr) auto;
  }
}
</style>
