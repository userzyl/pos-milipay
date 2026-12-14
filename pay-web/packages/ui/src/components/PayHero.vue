<script setup lang="ts">
import type { PayHeroItem } from '../types'

/**
 * 首屏大数字磁贴（首页 / 工作台）。
 *
 * 值由服务端或页面格式化后传入，组件只负责层级与装饰；
 * 无数据时显示破折号，不显示 0，避免把"未加载"读成"业务为零"。
 */
withDefaults(
  defineProps<{
    items: readonly PayHeroItem[]
    label?: string
    title?: string
    hint?: string
  }>(),
  {
    label: '',
    title: '',
    hint: ''
  }
)
</script>

<template>
  <section class="pay-hero" :aria-label="label || title || undefined">
    <header v-if="title || hint" class="pay-hero__head">
      <h2 v-if="title" class="pay-hero__title">{{ title }}</h2>
      <p v-if="hint" class="pay-hero__hint">{{ hint }}</p>
    </header>

    <div class="pay-hero__grid" :class="`is-${Math.min(items.length, 4)}`">
      <article
        v-for="(item, index) in items"
        :key="item.label"
        class="pay-hero__tile"
        :class="[`is-${item.tone ?? 'neutral'}`, { 'is-lead': index === 0 }]"
      >
        <span class="pay-hero__label">{{ item.label }}</span>
        <strong class="pay-hero__value tabular">
          {{ item.value || '—'
          }}<small v-if="item.unit" class="pay-hero__unit">{{ item.unit }}</small>
        </strong>
        <span v-if="item.hint" class="pay-hero__note">{{ item.hint }}</span>
      </article>
      <slot />
    </div>
  </section>
</template>

<style scoped>
.pay-hero {
  margin-bottom: var(--space-4);
}

.pay-hero__head {
  display: flex;
  gap: var(--space-3);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.pay-hero__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.pay-hero__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.pay-hero__grid {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
}

.pay-hero__grid.is-1 {
  grid-template-columns: minmax(0, 1fr);
}

.pay-hero__grid.is-2 {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

/* 3 项时首项加宽 40%，形成「主 + 副」节奏，避免三等分看起来像统计表 */
.pay-hero__grid.is-3 {
  grid-template-columns: 1.4fr 1fr 1fr;
}

.pay-hero__grid.is-4 {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.pay-hero__tile {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 16px 20px;
  min-height: 112px;
  overflow: hidden;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--shadow-1),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.3);
  transition:
    box-shadow var(--dur-base) var(--ease-out),
    transform var(--dur-base) var(--ease-out);
  animation: pay-stagger-in var(--dur-base) var(--ease-out) both;
}

/* 磁贴逐项入场：最多 6 档延迟 */
.pay-hero__tile:nth-child(2) {
  animation-delay: 48ms;
}

.pay-hero__tile:nth-child(3) {
  animation-delay: 96ms;
}

.pay-hero__tile:nth-child(4) {
  animation-delay: 144ms;
}

.pay-hero__tile:nth-child(5) {
  animation-delay: 192ms;
}

.pay-hero__tile:nth-child(n + 6) {
  animation-delay: 240ms;
}

.pay-hero__tile:hover {
  box-shadow:
    var(--shadow-2),
    inset 0 1px 0 var(--glass-border);
  transform: translateY(-2px);
}

/* 主磁贴：品牌渐变微染 + 2px 顶沿，一屏只有一处 */
.pay-hero__tile.is-lead {
  padding: 20px 24px;
  min-height: 132px;
  background:
    radial-gradient(circle at 100% 100%, var(--accent-soft), transparent 68%),
    var(--brand-gradient-soft), var(--glass-bg);
  border-color: var(--border);
}

.pay-hero__tile.is-lead::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
}

.pay-hero__label {
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label);
  letter-spacing: 0.04em;
}

.pay-hero__value {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-kpi-sm);
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
  line-height: 1.22;
}

.pay-hero__tile.is-lead .pay-hero__value {
  font-weight: 650;
  font-size: var(--text-kpi);
  letter-spacing: -0.025em;
  line-height: 1.18;
}

.pay-hero__unit {
  margin-left: 4px;
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label);
}

.pay-hero__note {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.pay-hero__tile.is-up .pay-hero__value {
  color: var(--up);
}

.pay-hero__tile.is-down .pay-hero__value {
  color: var(--down);
}

.pay-hero__tile.is-warn .pay-hero__value {
  color: var(--warn);
}

@media (width <= 900px) {
  .pay-hero__grid.is-4,
  .pay-hero__grid.is-3 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (width <= 640px) {
  .pay-hero__grid.is-4,
  .pay-hero__grid.is-3,
  .pay-hero__grid.is-2 {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-hero__tile {
    animation: none;
  }

  .pay-hero__tile:hover {
    transform: none;
  }
}
</style>
