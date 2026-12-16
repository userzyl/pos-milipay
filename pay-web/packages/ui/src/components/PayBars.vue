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
/* ── 横向条形：6px 细条 + 圆角端点 + 数值右对齐 ─────────────────
 * 条从 8px 收到 6px：细条更像"刻度"而不是"进度条"，在一列里对比时
 * 视线只落在长度上，不被色块体积干扰。
 * 轨道用 surface-2（凹陷），不用 accent-soft —— 否则空白段也被染成主色，
 * 读起来像"全部都有一点值"。 */
.pay-bars__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-bars__row {
  display: grid;
  grid-template-columns: minmax(88px, 108px) minmax(64px, 1fr) auto;
  gap: var(--space-3);
  align-items: center;
}

.pay-bars__label {
  overflow: hidden;
  color: var(--ink-2);
  font-size: var(--text-label-sm);
  line-height: 1.4;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-bars__track {
  display: block;
  height: 6px;
  overflow: hidden;
  background: var(--surface-2);
  border-radius: var(--radius-pill);
}

/* 填充分两种情况：tone 决定颜色（由行内 style 注入 width 与 background），
 * 这里只负责形状与生长动画。宽度不用 transition 动画（会触发 layout），
 * 改成一次性 scaleX 生长：视觉上等价，但全程只在合成层。 */
.pay-bars__fill {
  display: block;
  height: 100%;
  border-radius: var(--radius-pill);
  transform-origin: left center;
  animation: pay-bars-grow var(--dur-slow) var(--ease-out) both;
}

.pay-bars__value {
  min-width: 3.5em;
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  text-align: right;
}

.pay-bars__hint {
  grid-column: 2 / -1;
  color: var(--ink-3);
  font-size: var(--text-micro);
  line-height: 1.5;
}

.pay-bars__empty {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-label-sm);
}

@keyframes pay-bars-grow {
  from {
    transform: scaleX(0);
  }

  to {
    transform: scaleX(1);
  }
}

@media (width <= 720px) {
  .pay-bars__row {
    grid-template-columns: 76px minmax(52px, 1fr) auto;
    gap: var(--space-2);
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-bars__fill {
    animation: none;
  }
}
</style>
