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
      </dd>
      <p v-if="item.delta || item.hint" class="pay-stat-strip__foot">
        <span v-if="item.delta" class="pay-stat-strip__delta">{{ item.delta }}</span>
        <span v-if="item.hint" class="pay-stat-strip__hint">{{ item.hint }}</span>
      </p>
    </div>
  </dl>
</template>

<style scoped>
/* ── 指标条：**1 主 + N 辅**的双层结构，不是"描边框里装 4 个等宽数字" ────
 * 旧实现的病灶（诊断 §2.1 实测）：四个指标等宽平铺、分隔只有一条极淡竖线、
 * 单位"个"紧贴数字 —— 主次全无，"渠道总数 4个"与"维护中 0个"权重相同。
 *
 * V7 三条对策：
 *   1. **主数独立成块**：首项拿 1.5 份宽度 + 34px + 光斑 + 左 4px 渐变条，
 *      其余辅数 22px，字号差 1.5 倍，「哪个数最重要」不靠口头说明；
 *   2. **辅数用分栏而不是描边**：一条 1px 竖线（上下留 16px）把 N 格分开，
 *      外部只有一层卡片边 —— 不再是"框里套数字"；
 *   3. **单位和趋势下沉**：单位降两级字阶 + ink-3；delta/hint 统一进
 *      `.foot` 行（12px），与主数拉开两个层级。
 *
 * 一屏只允许一处光斑（首项），禁止给辅数也加。
 *
 * 布局用 flex 而不是 grid：需要「首项 1.5 份 + 其余均分」，
 * 而 grid 里 `1.5fr` 与 `repeat(auto-fit, ...)` 不能混写（后者是固定轨道函数，
 * 与显式轨道并存会整条声明失效）。flex + flex-grow 是唯一能同时表达
 * "主数更宽"与"辅数数量不定"的写法。 */
.pay-stat-strip {
  display: flex;
  flex-wrap: wrap;
  margin: 0 0 var(--space-4);
  overflow: hidden;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

.pay-stat-strip__item {
  position: relative;
  display: flex;
  flex: 1 1 150px;
  flex-direction: column;
  min-width: 0;
  padding: var(--space-4) var(--space-5);
  transition: background-color var(--dur-fast) var(--ease-out);
  animation: pay-stagger-in var(--dur-base) var(--ease-out) both;
}

/* 逐项入场：最多 6 档，之后统一延迟 */
.pay-stat-strip__item:nth-child(2) {
  animation-delay: calc(var(--stagger-step) * 1);
}

.pay-stat-strip__item:nth-child(3) {
  animation-delay: calc(var(--stagger-step) * 2);
}

.pay-stat-strip__item:nth-child(4) {
  animation-delay: calc(var(--stagger-step) * 3);
}

.pay-stat-strip__item:nth-child(5) {
  animation-delay: calc(var(--stagger-step) * 4);
}

.pay-stat-strip__item:nth-child(n + 6) {
  animation-delay: calc(var(--stagger-step) * 5);
}

.pay-stat-strip__item:hover {
  background: var(--row-hover);
}

/* 分栏线：只画在"非首项"左边，上下留 16px 不通到边缘 —— 让人读成"分栏"
 * 而不是"一句话被切开"（这正是旧版那条极淡竖线的问题）。 */
.pay-stat-strip__item + .pay-stat-strip__item::before {
  position: absolute;
  top: var(--space-4);
  bottom: var(--space-4);
  left: 0;
  width: 1px;
  content: '';
  background: var(--border);
}

/* ── 主数（首项）：一屏唯一的光斑 + 左 4px 渐变条 + 1.5 份面积 ─────
 * 面积 1.5 份 + 字号 34 vs 22：两个维度同时拉开，才是"主次分明"；
 * 只改字号（旧版做法）在小屏上会被压平，只改宽度则像"随便加宽了一格"。 */
.pay-stat-strip__item.is-lead {
  flex-grow: 1.5;
  background: var(--grad-tile), var(--surface-1);
}

.pay-stat-strip__item.is-lead::after {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 4px;
  content: '';
  background: var(--brand-gradient);
}

/* 标签：12px / ink-3 / 0.04em。它回答"这是什么"，永远最小 */
.pay-stat-strip__label {
  display: block;
  color: var(--ink-3);
  font-weight: var(--weight-medium);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
  line-height: 1.4;
}

/* 主数-单位：一条基线对齐。数字与单位必须不同字阶（A12） */
.pay-stat-strip__value {
  display: flex;
  gap: 5px;
  align-items: baseline;
  margin: var(--space-2) 0 0;
  color: var(--ink-1);
}

.pay-stat-strip__number {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-kpi-sm);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  line-height: var(--leading-tight);
}

/* 主数 34px：与辅数 22px 形成 1.5 倍字号差，这是"层次"的量化定义 */
.is-lead .pay-stat-strip__number {
  font-size: var(--text-kpi-xl);
  font-weight: var(--weight-bold);
  letter-spacing: var(--tracking-kpi);
  line-height: 1.08;
}

/* 语义色只染数字，不染标签/底色/单位（避免整块变色） */
.pay-stat-strip__value.is-up .pay-stat-strip__number {
  color: var(--up);
}

.pay-stat-strip__value.is-down .pay-stat-strip__number {
  color: var(--down);
}

.pay-stat-strip__value.is-warn .pay-stat-strip__number {
  color: var(--warn);
}

/* 单位：降两级字阶 + ink-3 + 不参与紧字距（否则"个/元"会粘上去） */
.pay-stat-strip__unit {
  color: var(--ink-3);
  font-weight: var(--weight-regular);
  font-size: var(--text-label-sm);
  letter-spacing: 0;
}

/* ── 第三层：趋势 + 说明合并成一行 foot，margin-top:auto 贴底 ──────
 * 用 auto 让它贴到格子底部：N 个格子高度不一时，说明行始终在同一条基线上。 */
.pay-stat-strip__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 4px var(--space-2);
  align-items: center;
  margin: auto 0 0;
  padding-top: var(--space-2);
}

/* 趋势胶囊：等宽数字 + 软底，无描边（描边胶囊是廉价后台体征） */
.pay-stat-strip__delta {
  flex: 0 0 auto;
  padding: 1px 7px;
  color: var(--ink-2);
  font-size: var(--text-micro);
  font-weight: var(--weight-medium);
  font-variant-numeric: tabular-nums;
  line-height: 18px;
  white-space: nowrap;
  background: var(--surface-2);
  border-radius: var(--radius-pill);
}

.is-lead .pay-stat-strip__delta {
  color: var(--accent);
  background: var(--accent-soft);
}

.pay-stat-strip__hint {
  flex: 1 1 auto;
  min-width: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.5;
}

/* 720 以下：主数与辅数各自占整行（1.5fr 在窄屏会挤成两字宽） */
@media (width <= 720px) {
  .pay-stat-strip {
    flex-direction: column;
  }

  .pay-stat-strip__item,
  .pay-stat-strip__item.is-lead {
    flex: 0 0 auto;
    padding: var(--space-3) var(--space-4);
  }

  /* 纵向堆叠时，分栏线改成顶部横线，方向随布局走 */
  .pay-stat-strip__item + .pay-stat-strip__item::before {
    top: 0;
    right: var(--space-4);
    left: var(--space-4);
    width: auto;
    height: 1px;
  }

  .is-lead .pay-stat-strip__number {
    font-size: var(--text-kpi);
  }
}

/*
 * 手机（<=480）：KPI 改为 2 列网格，且只保留主卡的 hint。
 *
 * 为什么不是每格都留 hint：4 个 hint 各占 2 行，会让 KPI 区从 200px 涨到 400px+，
 * 把"真正的数据表"推到首屏之外 —— 而用户打开这页是来看数据的，不是看解释。
 * 保留主卡 hint 是因为它承载这一组指标的口径（如"已接入的全部渠道"），
 * 丢了读者就不知道这些数字的分母是什么。
 */
@media (width <= 480px) {
  .pay-stat-strip {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .pay-stat-strip__item {
    flex: none;
    padding: var(--space-3) var(--space-4);
  }

  /* 网格布局下分栏线会错位，统一关掉，靠间距区分 */
  .pay-stat-strip__item::before {
    display: none;
  }

  /* 非主卡的说明性 hint 收起：它们对"读数字"没有增量信息 */
  .pay-stat-strip__item:not(.is-lead) .pay-stat-strip__hint {
    display: none;
  }

  .is-lead {
    grid-column: 1 / -1;
  }

  .is-lead .pay-stat-strip__number {
    font-size: var(--text-kpi);
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-stat-strip__item {
    animation: none;
  }
}
</style>
