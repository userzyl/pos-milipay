<script setup lang="ts">
import { computed } from 'vue'
import type { PayRingSegment } from '../types'

/**
 * 环形占比（零依赖内联 SVG）。
 *
 * 只接收已聚合好的分段，组件不做业务换算；`total` 为 0 时不画环，
 * 直接显示空文案，避免"空数据画成一个满环"的误读。
 */
const props = withDefaults(
  defineProps<{
    segments: readonly PayRingSegment[]
    label?: string
    unit?: string
    size?: number
    emptyText?: string
  }>(),
  {
    label: '',
    unit: '',
    size: 132,
    emptyText: '暂无数据'
  }
)

const TONE_COLOR: Readonly<Record<string, string>> = {
  up: 'var(--chart-1)',
  down: 'var(--down)',
  warn: 'var(--warn)',
  neutral: 'var(--chart-2)'
}

const total = computed(() =>
  props.segments.reduce((sum, item) => sum + (Number.isFinite(item.value) ? item.value : 0), 0)
)

const radius = computed(() => props.size / 2 - 10)
const circumference = computed(() => 2 * Math.PI * radius.value)

const arcs = computed(() => {
  if (total.value <= 0) return []
  let offset = 0
  return props.segments.map((item) => {
    const ratio = item.value / total.value
    const length = ratio * circumference.value
    const arc = {
      key: item.label,
      color: TONE_COLOR[item.tone ?? 'neutral'] ?? TONE_COLOR['neutral'],
      dash: `${length} ${circumference.value - length}`,
      offset: -offset,
      percent: Math.round(ratio * 1000) / 10
    }
    offset += length
    return arc
  })
})

const centerValue = computed(() => String(total.value))
</script>

<template>
  <div class="pay-ring" :style="{ '--ring-size': `${size}px` }">
    <div class="pay-ring__chart">
      <svg
        v-if="total > 0"
        :width="size"
        :height="size"
        :viewBox="`0 0 ${size} ${size}`"
        role="img"
        :aria-label="`${label || '占比'}：共 ${centerValue}${unit}`"
      >
        <circle
          class="pay-ring__track"
          :cx="size / 2"
          :cy="size / 2"
          :r="radius"
          fill="none"
          stroke-width="10"
        />
        <circle
          v-for="arc in arcs"
          :key="arc.key"
          class="pay-ring__arc"
          :cx="size / 2"
          :cy="size / 2"
          :r="radius"
          fill="none"
          stroke-width="10"
          stroke-linecap="round"
          :stroke="arc.color"
          :stroke-dasharray="arc.dash"
          :stroke-dashoffset="arc.offset"
          :transform="`rotate(-90 ${size / 2} ${size / 2})`"
        />
      </svg>
      <div v-else class="pay-ring__empty">{{ emptyText }}</div>
      <div v-if="total > 0" class="pay-ring__center" aria-hidden="true">
        <strong class="pay-ring__value">{{ centerValue }}</strong>
        <span class="pay-ring__unit">{{ unit }}</span>
      </div>
    </div>

    <ul v-if="total > 0" class="pay-ring__legend">
      <li v-for="arc in arcs" :key="`legend-${arc.key}`" class="pay-ring__legend-item">
        <span class="pay-ring__dot" :style="{ background: arc.color }" aria-hidden="true" />
        <span class="pay-ring__legend-label">{{ arc.key }}</span>
        <span class="pay-ring__legend-value tabular">{{ arc.percent }}%</span>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.pay-ring {
  display: flex;
  gap: 18px;
  align-items: center;
}

.pay-ring__chart {
  position: relative;
  flex: 0 0 var(--ring-size);
  width: var(--ring-size);
  height: var(--ring-size);
}

.pay-ring__track {
  stroke: var(--panel-2);
}

.pay-ring__arc {
  transition: stroke-dasharray var(--dur-3) var(--ease-out);
}

.pay-ring__center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.pay-ring__value {
  color: var(--ink-1);
  font-weight: 650;
  font-size: 22px;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
}

.pay-ring__unit {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.pay-ring__empty {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--ink-3);
  font-size: var(--text-label);
  border: 1px dashed var(--border-strong);
  border-radius: 50%;
}

.pay-ring__legend {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-ring__legend-item {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--ink-2);
  font-size: var(--text-label);
}

.pay-ring__dot {
  flex: 0 0 8px;
  width: 8px;
  height: 8px;
  border-radius: var(--radius-pill);
}

.pay-ring__legend-label {
  min-width: 4em;
}

.pay-ring__legend-value {
  color: var(--ink-1);
  font-weight: 600;
}
</style>
