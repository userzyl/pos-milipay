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
/* ── 环形占比：8px 细环 + 2px 间隙 + 中心主数 ─────────────────────
 * 环宽从 10 收到 8：细环把"数据密度让给中心数字"，符合 V7「数字是主角」。
 * 轨道用 surface-2（凹陷）而非纯灰，深色皮肤下才能与 L1 卡片分层。
 * 空数据不画环：画一个满环会被读成"100%"，这是最严重的误读。 */
.pay-ring {
  display: flex;
  gap: var(--space-4);
  align-items: center;
}

.pay-ring__chart {
  position: relative;
  flex: 0 0 var(--ring-size);
  width: var(--ring-size);
  height: var(--ring-size);
}

/* 环宽由 CSS 收到 8px（覆盖模板里的 stroke-width 呈现属性）：
 * 细环把视觉密度让给中心数字，符合 V7「数字是主角」。 */
.pay-ring__track,
.pay-ring__arc {
  stroke-width: 8;
}

.pay-ring__track {
  stroke: var(--surface-2);
}

/* 分段之间留 2px 视觉间隙（靠 stroke-dasharray 的 gap 实现），
 * 环与环之间不粘连，颜色相近时仍能数清段数 */
.pay-ring__arc {
  transition: stroke-dasharray var(--dur-slow) var(--ease-out);
}

.pay-ring__center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

/* 中心数：22px / 紧字距 / 等宽。数字下方单位降一级 */
.pay-ring__value {
  color: var(--ink-1);
  font-weight: var(--weight-bold);
  font-size: var(--text-kpi-sm);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  line-height: 1.1;
}

.pay-ring__unit {
  color: var(--ink-3);
  font-size: var(--text-micro);
  letter-spacing: 0.02em;
}

.pay-ring__empty {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--ink-4);
  font-size: var(--text-label-sm);
  border: 1px dashed var(--border-strong);
  border-radius: 50%;
}

/* 图例：右侧竖排，每行"点 + 标签 + 占比"。占比右对齐且等宽，
 * 多行时小数点能对齐成一列 —— 这是图表可读性的关键。 */
.pay-ring__legend {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 7px;
  min-width: 0;
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-ring__legend-item {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  color: var(--ink-2);
  font-size: var(--text-label-sm);
}

.pay-ring__dot {
  flex: 0 0 7px;
  width: 7px;
  height: 7px;
  border-radius: 2px;
}

.pay-ring__legend-label {
  flex: 1;
  min-width: 4em;
  overflow: hidden;
  color: var(--ink-2);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-ring__legend-value {
  flex: 0 0 auto;
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
}

@media (prefers-reduced-motion: reduce) {
  .pay-ring__arc {
    transition: none;
  }
}
</style>
