<script setup lang="ts">
import type { PayStatItem } from '../types'

/**
 * 指标条（二期基座）。
 *
 * 用在列表页顶部回答"这一屏最要紧的三个数是什么"：首项当主数（34px），
 * 其余作辅数（20px）。数值由页面格式化，组件不做单位换算也不做四则运算。
 */
withDefaults(
  defineProps<{
    items: readonly PayStatItem[]
    label?: string
  }>(),
  {
    label: '关键指标'
  }
)
</script>

<template>
  <dl class="pay-stat-strip" :aria-label="label">
    <div
      v-for="(item, index) in items"
      :key="item.label"
      class="pay-stat-strip__item"
      :class="{ 'is-lead': index === 0 }"
    >
      <dt class="pay-stat-strip__label">{{ item.label }}</dt>
      <dd class="pay-stat-strip__value" :class="item.tone ? `is-${item.tone}` : undefined">
        <span class="pay-stat-strip__number">{{ item.value }}</span>
        <span v-if="item.unit" class="pay-stat-strip__unit">{{ item.unit }}</span>
        <span v-if="item.delta" class="pay-stat-strip__delta">{{ item.delta }}</span>
      </dd>
      <p v-if="item.hint" class="pay-stat-strip__hint">{{ item.hint }}</p>
    </div>
  </dl>
</template>

<style scoped>
.pay-stat-strip {
  display: grid;
  gap: 0;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  margin: 0 0 var(--space-4);
  overflow: hidden;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--glass-shadow),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.35);
}

.pay-stat-strip__item {
  position: relative;
  padding: var(--space-3) var(--space-4);
  transition: background-color var(--dur-fast) var(--ease-out);
  animation: pay-stagger-in var(--dur-base) var(--ease-out) both;
}

/* 指标条逐项入场：最多 6 档，之后统一延迟，避免长列表拖尾 */
.pay-stat-strip__item:nth-child(2) {
  animation-delay: 48ms;
}

.pay-stat-strip__item:nth-child(3) {
  animation-delay: 96ms;
}

.pay-stat-strip__item:nth-child(4) {
  animation-delay: 144ms;
}

.pay-stat-strip__item:nth-child(5) {
  animation-delay: 192ms;
}

.pay-stat-strip__item:nth-child(n + 6) {
  animation-delay: 240ms;
}

.pay-stat-strip__item:hover {
  background: var(--row-hover);
}

.pay-stat-strip__item.is-lead {
  background: var(--brand-gradient-soft), transparent;
}

/* 首项顶沿 2px 品牌渐变：全站允许渐变的装饰之一 */
.pay-stat-strip__item.is-lead::after {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
}

.pay-stat-strip__item + .pay-stat-strip__item::before {
  position: absolute;
  top: var(--space-3);
  bottom: var(--space-3);
  left: 0;
  width: 1px;
  content: '';
  background: var(--border);
}

.pay-stat-strip__label {
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label);
  letter-spacing: 0.02em;
}

.pay-stat-strip__value {
  display: flex;
  gap: 6px;
  align-items: baseline;
  margin: 6px 0 0;
  color: var(--ink-1);
}

.pay-stat-strip__number {
  font-weight: 600;
  font-size: var(--text-title);
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.01em;
}

.is-lead .pay-stat-strip__number {
  font-size: var(--text-kpi);
  font-weight: 650;
  letter-spacing: -0.025em;
}

.pay-stat-strip__value.is-up .pay-stat-strip__number {
  color: var(--up);
}

.pay-stat-strip__value.is-down .pay-stat-strip__number {
  color: var(--down);
}

.pay-stat-strip__value.is-warn .pay-stat-strip__number {
  color: var(--warn);
}

.pay-stat-strip__unit {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.pay-stat-strip__delta {
  padding: 1px 8px;
  color: var(--ink-2);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
}

.pay-stat-strip__hint {
  margin: var(--space-1) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.5;
}

@media (prefers-reduced-motion: reduce) {
  .pay-stat-strip__item {
    animation: none;
  }
}
</style>
