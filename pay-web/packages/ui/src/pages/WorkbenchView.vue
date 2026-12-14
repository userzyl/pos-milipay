<script setup lang="ts">
import type { WorkbenchCard } from '../types'

/**
 * 工作台壳（P3-03）。
 *
 * 指标只展示服务端下发值；卡片为空时显示页面说明，不显示空白区。
 * 视觉：首卡跨列放大做层级，其余等宽；不引图表库（守 F10 §5.3 体积预算）。
 */
withDefaults(
  defineProps<{
    title: string
    description?: string
    cards?: readonly WorkbenchCard[]
  }>(),
  {
    description: '',
    cards: () => []
  }
)
</script>

<template>
  <section class="pay-workbench">
    <header class="pay-workbench__header">
      <h1 class="pay-workbench__title">{{ title }}</h1>
      <p v-if="description" class="pay-workbench__description">{{ description }}</p>
    </header>
    <div v-if="cards.length > 0" class="pay-workbench__cards">
      <article v-for="card in cards" :key="card.label" class="pay-workbench__card">
        <h2 class="pay-workbench__card-title">{{ card.label }}</h2>
        <strong class="pay-workbench__value">{{ card.value }}</strong>
        <p v-if="card.description" class="pay-workbench__card-description">
          {{ card.description }}
        </p>
      </article>
    </div>
    <div v-else class="pay-workbench__blank">
      <span class="pay-workbench__orb" aria-hidden="true" />
      <div class="pay-workbench__blank-text">
        <strong>今天没有待处理的指标</strong>
        <p>
          左侧菜单已按你的权限裁剪；渠道、交易、结算、治理任选一处进入。指标只显示服务端下发的真实值，
          没数据时这里保持空白，不摆占位数字。
        </p>
      </div>
    </div>
    <slot />
  </section>
</template>

<style scoped>
.pay-workbench__header {
  display: flex;
  gap: 16px;
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: 14px;
  margin-bottom: 20px;
  border-bottom: 1px solid var(--border);
}

.pay-workbench__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-title);
  letter-spacing: -0.015em;
}

.pay-workbench__description {
  margin: 0;
  color: var(--ink-3);
  font-size: 12px;
}

.pay-workbench__cards {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  margin-bottom: 20px;
}

.pay-workbench__card {
  position: relative;
  padding: 16px 18px;
  overflow: hidden;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--shadow-1),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.3);
  transition:
    transform var(--dur-base) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out),
    border-color var(--dur-base) var(--ease-out);
}

.pay-workbench__card:hover {
  border-color: var(--border-strong);
  box-shadow:
    var(--shadow-2),
    inset 0 1px 0 var(--glass-border);
  transform: translateY(-2px);
}

.pay-workbench__card:first-child {
  grid-column: span 2;
  background:
    radial-gradient(120% 140% at 0% 0%, var(--glow-2), transparent 58%), var(--brand-gradient-soft),
    var(--glass-bg);
}

/* 首卡顶沿品牌渐变细线：整屏唯一的高饱和装饰 */
.pay-workbench__card:first-child::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
  opacity: 0.9;
}

.pay-workbench__card-title {
  margin: 0 0 8px;
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label);
  letter-spacing: 0.04em;
}

.pay-workbench__value {
  display: block;
  color: var(--ink-1);
  font-weight: 600;
  font-size: 24px;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.01em;
}

.pay-workbench__card:first-child .pay-workbench__value {
  font-size: var(--text-kpi);
  letter-spacing: -0.02em;
}

.pay-workbench__card-description {
  margin: 8px 0 0;
  color: var(--ink-3);
  font-size: 12px;
}

/* 无指标时的首屏：只用渐变与线框做“控制室”气质，不塞任何假数字 */
.pay-workbench__blank {
  position: relative;
  display: flex;
  gap: 24px;
  align-items: center;
  min-height: 180px;
  padding: 28px 32px;
  overflow: hidden;
  background:
    radial-gradient(120% 140% at 0% 0%, var(--glow-2), transparent 56%),
    radial-gradient(100% 120% at 100% 100%, var(--glow-1), transparent 60%), var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--glass-shadow),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.3);
}

.pay-workbench__blank::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
  opacity: 0.85;
}

.pay-workbench__orb {
  flex: 0 0 96px;
  width: 96px;
  height: 96px;
  background: var(--grad-aurora);
  border-radius: 50%;
  filter: blur(2px);
  opacity: 0.75;
  box-shadow: 0 0 60px rgb(34 211 238 / 35%);
}

.pay-workbench__blank-text {
  position: relative;
  max-width: 560px;
}

.pay-workbench__blank-text strong {
  display: block;
  margin-bottom: 6px;
  color: var(--ink-1);
  font-weight: 650;
  font-size: 16px;
}

.pay-workbench__blank-text p {
  margin: 0;
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.8;
}

@media (width <= 720px) {
  .pay-workbench__card:first-child {
    grid-column: span 1;
  }

  .pay-workbench__blank {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
