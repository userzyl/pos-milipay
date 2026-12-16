<script setup lang="ts">
import { computed } from 'vue'
import type { PayLinePoint } from '../types'

/**
 * 折线 / 面积图（零依赖内联 SVG）。
 *
 * 只为工作台这类"一眼看趋势"的场景服务：7~30 个点、单指标、不做缩放与图例。
 * 组件不换算业务含义：`value` 决定高度，`display` 只是点上/悬停时显示的已格式化串。
 */
const props = withDefaults(
  defineProps<{
    items: readonly PayLinePoint[]
    /** 无障碍名称，例如「近 7 日交易额」。 */
    label?: string
    /** 数值单位，仅用于 aria 描述。 */
    unit?: string
    height?: number
    emptyText?: string
  }>(),
  { label: '', unit: '', height: 180, emptyText: '暂无数据' }
)

const WIDTH = 600
const PAD_X = 18
const PAD_TOP = 30
const PAD_BOTTOM = 26

const values = computed(() => props.items.map((item) => (Number.isFinite(item.value) ? item.value : 0)))

/** 取一个"好读"的上限：1/2/5 × 10^n，避免出现 137 这种刻度。 */
const ceiling = computed(() => {
  const max = Math.max(0, ...values.value)
  if (max <= 0) return 1
  const magnitude = Math.pow(10, Math.floor(Math.log10(max)))
  const normalized = max / magnitude
  const step = normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 5 ? 5 : 10
  return step * magnitude
})

const points = computed(() => {
  const list = values.value
  if (list.length === 0) return []
  const innerW = WIDTH - PAD_X * 2
  const innerH = props.height - PAD_TOP - PAD_BOTTOM
  const stepX = list.length > 1 ? innerW / (list.length - 1) : 0
  return list.map((value, index) => {
    const ratio = ceiling.value > 0 ? value / ceiling.value : 0
    return {
      x: PAD_X + stepX * index,
      y: PAD_TOP + innerH - ratio * innerH,
      value,
      label: props.items[index]?.label ?? '',
      display: props.items[index]?.display ?? String(value)
    }
  })
})

const linePath = computed(() => {
  const list = points.value
  if (list.length === 0) return ''
  return list.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ')
})

const areaPath = computed(() => {
  const list = points.value
  if (list.length === 0) return ''
  const baseY = props.height - PAD_BOTTOM
  const first = list[0]
  const last = list[list.length - 1]
  if (!first || !last) return ''
  return `M${first.x.toFixed(1)},${baseY} ${list
    .map((p) => `L${p.x.toFixed(1)},${p.y.toFixed(1)}`)
    .join(' ')} L${last.x.toFixed(1)},${baseY} Z`
})

const gridLines = computed(() =>
  [0, 0.25, 0.5, 0.75, 1].map((ratio) => ({
    ratio,
    y: PAD_TOP + (props.height - PAD_TOP - PAD_BOTTOM) * (1 - ratio)
  }))
)

/** 点太多时只保留首尾与中间，避免标签互相压住。 */
const labeledIndexes = computed(() => {
  const total = points.value.length
  if (total <= 8) return new Set(points.value.map((_, i) => i))
  const keep = new Set<number>([0, total - 1, Math.floor((total - 1) / 2)])
  return keep
})

const summary = computed(() => {
  const list = props.items
  if (list.length === 0) return `${props.label || '趋势图'}：${props.emptyText}`
  const first = list[0]
  const last = list[list.length - 1]
  return `${props.label || '趋势图'}：${list.length} 个点，从 ${first?.display ?? ''} 到 ${last?.display ?? ''}${props.unit}`
})
</script>

<template>
  <div class="pay-line" :style="{ '--chart-height': `${height}px` }">
    <svg
      v-if="points.length > 0"
      class="pay-line__svg"
      :viewBox="`0 0 ${WIDTH} ${height}`"
      preserveAspectRatio="none"
      role="img"
      :aria-label="summary"
    >
      <defs>
        <linearGradient :id="`pay-line-fill`" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stop-color="var(--chart-1)" stop-opacity="0.28" />
          <stop offset="100%" stop-color="var(--chart-1)" stop-opacity="0.02" />
        </linearGradient>
      </defs>

      <line
        v-for="grid in gridLines"
        :key="grid.ratio"
        :x1="PAD_X"
        :x2="WIDTH - PAD_X"
        :y1="grid.y"
        :y2="grid.y"
        class="pay-line__grid"
      />

      <path :d="areaPath" fill="url(#pay-line-fill)" />
      <path :d="linePath" class="pay-line__line" fill="none" />

      <g v-for="(point, index) in points" :key="index">
        <circle :cx="point.x" :cy="point.y" r="3.5" class="pay-line__dot">
          <title>{{ point.label }}：{{ point.display }}</title>
        </circle>
        <text
          v-if="points.length <= 8 && point.value > 0"
          :x="point.x"
          :y="point.y - 9"
          class="pay-line__value"
          text-anchor="middle"
        >
          {{ point.display }}
        </text>
      </g>
    </svg>

    <p v-else class="pay-line__empty">{{ emptyText }}</p>

    <ol v-if="points.length > 0" class="pay-line__axis">
      <li v-for="(point, index) in points" :key="index">
        <span v-if="labeledIndexes.has(index)" class="pay-line__axis-label">{{ point.label }}</span>
      </li>
    </ol>
  </div>
</template>

<style scoped>
.pay-line {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  width: 100%;
}

.pay-line__svg {
  display: block;
  width: 100%;
  height: var(--chart-height);
  overflow: visible;
}

.pay-line__grid {
  stroke: var(--grid-line);
  stroke-width: 1;
  stroke-dasharray: 3 4;
}

.pay-line__line {
  stroke: var(--chart-1);
  stroke-width: 2.4;
  stroke-linecap: round;
  stroke-linejoin: round;
  vector-effect: non-scaling-stroke;
}

.pay-line__dot {
  fill: var(--panel);
  stroke: var(--chart-1);
  stroke-width: 2;
  vector-effect: non-scaling-stroke;
}

.pay-line__value {
  fill: var(--ink-4);
  font-family: var(--font-mono);
  font-size: 10px;
  font-variant-numeric: tabular-nums;
}

.pay-line__axis {
  display: flex;
  justify-content: space-between;
  margin: 0;
  padding: 0 var(--space-1);
  list-style: none;
}

.pay-line__axis li {
  flex: 1;
  min-width: 0;
  color: var(--ink-4);
  font-size: var(--text-caption);
  text-align: center;
  white-space: nowrap;
}

.pay-line__axis-label {
  display: inline-block;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pay-line__empty {
  display: grid;
  place-items: center;
  height: var(--chart-height);
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  background: var(--panel-2);
  border-radius: var(--radius-md);
}
</style>
