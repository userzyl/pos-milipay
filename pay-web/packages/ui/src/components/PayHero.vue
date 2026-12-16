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
/* ── 首屏磁贴：不是"4 个白盒子"，而是"1 个主磁贴 + 3 个副磁贴" ────────
 * 解决旧观感的三处硬改：
 *   1. 首项（is-lead）跨 2 列并放大字号 34px，破掉"四等分"的表格感；
 *   2. 每块左上角一条 3px 色条（语义色/品牌色），磁贴之间有视觉锚点；
 *   3. 磁贴内三级信息：label(12) / value(34|22) / note(12)，不再是"大字孤悬"。
 * 网格：≥900px 时 1 主 3 副按 1.6fr : 1fr : 1fr : 1fr 分配，主磁贴有真实面积优势。 */
.pay-hero {
  margin-bottom: var(--space-5);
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
  font-weight: var(--weight-semibold);
  font-size: var(--text-section);
  letter-spacing: var(--tracking-tight);
}

.pay-hero__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  font-variant-numeric: tabular-nums;
}

.pay-hero__grid {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
}

.pay-hero__grid.is-1 {
  grid-template-columns: minmax(0, 1fr);
}

.pay-hero__grid.is-2 {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

/* 3 项：首项 1.5 倍宽，形成「主 + 副」节奏，避免三等分像统计表 */
.pay-hero__grid.is-3 {
  grid-template-columns: 1.5fr 1fr 1fr;
}

/* 4 项：首项占 1.6 份，其余各 1 份 —— 主磁贴有真实面积优势而不是只改字号 */
.pay-hero__grid.is-4 {
  grid-template-columns: 1.6fr repeat(3, minmax(0, 1fr));
}

/* ── 磁贴基座：L1 表面 + 细线 + shadow-1；hover 抬到 shadow-2 并上移 2px ── */
.pay-hero__tile {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: var(--space-4) var(--space-5);
  min-height: 108px;
  overflow: hidden;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
  transition:
    box-shadow var(--dur-base) var(--ease-out),
    transform var(--dur-base) var(--ease-out),
    border-color var(--dur-base) var(--ease-out);
  animation: pay-stagger-in var(--dur-base) var(--ease-out) both;
}

/* 磁贴逐项入场：最多 6 档延迟 */
.pay-hero__tile:nth-child(2) {
  animation-delay: calc(var(--stagger-step) * 1);
}

.pay-hero__tile:nth-child(3) {
  animation-delay: calc(var(--stagger-step) * 2);
}

.pay-hero__tile:nth-child(4) {
  animation-delay: calc(var(--stagger-step) * 3);
}

.pay-hero__tile:nth-child(5) {
  animation-delay: calc(var(--stagger-step) * 4);
}

.pay-hero__tile:nth-child(n + 6) {
  animation-delay: calc(var(--stagger-step) * 5);
}

.pay-hero__tile:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-2);
  transform: translateY(-2px);
}

/* 左沿 3px 色条：所有磁贴都有，语义色磁贴用自己的色，中性磁贴用主色。
 * 这是"这不是白盒子"的第一眼信号，也提供纵向扫读的定位带。 */
.pay-hero__tile::before {
  position: absolute;
  top: var(--space-3);
  bottom: var(--space-3);
  left: 0;
  width: 3px;
  content: '';
  background: var(--accent);
  border-radius: 0 var(--radius-pill) var(--radius-pill) 0;
  opacity: 0.55;
}

.pay-hero__tile.is-up::before {
  background: var(--up);
  opacity: 0.8;
}

.pay-hero__tile.is-down::before {
  background: var(--down);
  opacity: 0.8;
}

.pay-hero__tile.is-warn::before {
  background: var(--warn);
  opacity: 0.8;
}

/* ── 主磁贴：唯一允许出现品牌渐变与光斑的地方 ─────────────────
 * 左条换成 3px 渐变（更长，从上到下），底色加一层极淡径向光斑。 */
.pay-hero__tile.is-lead {
  padding: var(--space-5) var(--space-6);
  min-height: 128px;
  background: var(--grad-tile), var(--surface-1);
  border-color: var(--border-strong);
}

.pay-hero__tile.is-lead::before {
  top: 0;
  bottom: 0;
  width: 4px;
  background: var(--brand-gradient);
  border-radius: 0;
  opacity: 1;
}

/* ── 文字三级 ─────────────────────────────────────────── */
.pay-hero__label {
  color: var(--ink-3);
  font-weight: var(--weight-medium);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
  line-height: 1.4;
}

.pay-hero__value {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-kpi-sm);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  line-height: var(--leading-tight);
}

/* 主磁贴数字：34px + 最紧字距。与副磁贴 22px 拉开 1.5 倍以上的字号差，
 * 这样"哪个数最重要"不靠口头说明，靠排版本身。 */
.pay-hero__tile.is-lead .pay-hero__value {
  margin-top: 2px;
  font-weight: var(--weight-bold);
  font-size: var(--text-kpi-xl);
  letter-spacing: var(--tracking-kpi);
  line-height: 1.08;
}

/* 单位：降两级字阶 + ink-3 + 不参与紧字距 */
.pay-hero__unit {
  margin-left: 4px;
  color: var(--ink-3);
  font-weight: var(--weight-regular);
  font-size: var(--text-label-sm);
  letter-spacing: 0;
}

.pay-hero__note {
  margin-top: auto;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  font-variant-numeric: tabular-nums;
  line-height: 1.5;
}

/* 语义色只染数字，不染卡片底与标签 */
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

  .pay-hero__tile.is-lead {
    min-height: 112px;
    padding: var(--space-4) var(--space-5);
  }
}

@media (width <= 640px) {
  .pay-hero__grid.is-4,
  .pay-hero__grid.is-3,
  .pay-hero__grid.is-2 {
    grid-template-columns: minmax(0, 1fr);
  }

  .pay-hero__tile.is-lead .pay-hero__value {
    font-size: var(--text-kpi);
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
