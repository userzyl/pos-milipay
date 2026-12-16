<script setup lang="ts">
import { computed, ref } from 'vue'

/**
 * 业务流程图（面向非技术运营人员）。
 *
 * 为什么做成"可折叠说明条"而不是一进来就铺满一屏：
 * 这个组件会挂在运营端每一个功能页上。如果默认展开，
 * 熟练操作者每天要先划过一大段说明才能看到表格，很快就会烦；
 * 一旦烦了，他们就会要求"干脆删掉它"——说明就再也没人看了。
 *
 * 所以默认只露一行「这个功能是干什么的」，想看流程再展开。
 * 一行也足够回答"我为什么要点进这个页面"。
 */

export interface FlowStepDoc {
  /** 步骤名：用动词开头的白话，不要用系统术语。 */
  readonly title: string
  /** 这一步在做什么。一句话，讲清动作与对象。 */
  readonly desc: string
  /** 这一步产出什么（单据、状态、配置）。没有产出可省略。 */
  readonly output?: string
  /** 这一步的卡点：什么情况下过不去。 */
  readonly gate?: string
}

export interface FlowDoc {
  readonly title: string
  /** 一句话说明这个功能解决什么问题（回答"为什么要用它"）。 */
  readonly why: string
  /** 分几步走。 */
  readonly steps: readonly FlowStepDoc[]
  /** 走完这套流程最终达成什么。 */
  readonly outcome: string
  /** 对应需求文档章节，方便核对无错配。 */
  readonly source: string
}

const props = withDefaults(
  defineProps<{
    doc: FlowDoc
    /** 是否默认展开。默认折叠，避免干扰日常操作。 */
    defaultOpen?: boolean
  }>(),
  { defaultOpen: false }
)

const open = ref(props.defaultOpen)

const stepCount = computed(() => props.doc.steps.length)
/** 窄屏时横向滚动，不能换行挤压——流程图换行就不再是"流向"。 */
const trackStyle = computed(() => {
  /*
   * 列宽随步骤数收缩，保证**一行放下全部步骤**。
   *
   * 为什么不让它自动折行：流程图一旦折行，最后一张会掉到第二行，
   * 而箭头仍指向右侧空白处，读者看到的是"流程走到第 4 步就断了"——
   * 这比文字挤一点严重得多。流程的意义在一个方向上看完。
   *
   * 4 步以内给足 220px；5 步及以上压到 190px，仍能一行放下，
   * 靠 line-height 与字号保证可读。
   */
  const count = Math.max(stepCount.value, 1)
  /*
   * 6 步以上继续压窄会挤到不可读，此时改用"两行等比"：
   * 每行最多 3 格，用 minmax(0,1fr) 保证不溢出容器。
   * 6 步 → 3+3，读者仍能按行阅读；比横向滚动好，也比单行挤成窄条好。
   */
  if (count >= 6) {
    const perRow = 3
    return { gridTemplateColumns: `repeat(${perRow}, minmax(0, 1fr))` }
  }
  const min = count <= 4 ? 220 : 190
  return { gridTemplateColumns: `repeat(${count}, minmax(${min}px, 1fr))` }
})
</script>

<template>
  <section class="flow" :class="{ 'is-open': open }" :aria-label="`${doc.title} 业务流程图`">
    <button type="button" class="flow__bar" :aria-expanded="open" @click="open = !open">
      <span class="flow__icon" aria-hidden="true">流程</span>
      <span class="flow__why">
        <strong class="flow__name">{{ doc.title }}</strong>
        <span class="flow__desc">{{ doc.why }}</span>
        <span class="flow__note">这是业务怎么走，不是本页的操作步骤</span>
      </span>
      <span class="flow__toggle">{{ open ? '收起流程' : '看业务流程' }}</span>
    </button>

    <div v-if="open" class="flow__body">
      <ol class="flow__track" :style="trackStyle">
        <li v-for="(step, index) in doc.steps" :key="step.title" class="flow__step">
          <div class="flow__head">
            <span class="flow__no" aria-hidden="true">{{ index + 1 }}</span>
            <span class="flow__title">{{ step.title }}</span>
          </div>
          <p class="flow__step-desc">{{ step.desc }}</p>
          <p v-if="step.output" class="flow__meta flow__meta--out">
            <span class="flow__tag">产出</span>{{ step.output }}
          </p>
          <p v-if="step.gate" class="flow__meta flow__meta--gate">
            <span class="flow__tag">卡点</span>{{ step.gate }}
          </p>
          <span v-if="index < stepCount - 1" class="flow__arrow" aria-hidden="true">→</span>
        </li>
      </ol>

      <div class="flow__goal">
        <span class="flow__goal-tag">最终达成</span>
        <span class="flow__goal-text">{{ doc.outcome }}</span>
      </div>

      <p class="flow__source">依据：{{ doc.source }}</p>
    </div>
  </section>
</template>

<style scoped>
/* ── 业务流程说明条：默认只露一行，展开才铺开 ─────────────────────
 * V7 修正（诊断 §2.4「顶部流程说明条喧宾夺主」）：
 *   - 折叠态压成 **34px 单行**，说明文字强制单行省略，不再折成两三行抢视线；
 *   - 标题降到 12px/600、说明 12px/ink-3，与页面标题（20px）断开层级；
 *   - 圆角从 lg 降到 md、去掉 hover 整体边框变化——它是"阅读材料"不是面板。
 * 展开后的步骤卡用 L2 凹陷面：说明内容"退到背景里"，不与主表格同权重。 */
.flow {
  margin: 0 0 var(--space-4);
  overflow: hidden;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  transition: border-color var(--dur-fast) var(--ease-out);
}

.flow:hover {
  border-color: var(--border-strong);
}

/* 折叠条本身是按钮：hover 整条微染，focus 用内嵌环（不外扩，避免贴边被裁） */
.flow__bar {
  display: flex;
  width: 100%;
  gap: var(--space-2);
  align-items: center;
  height: 34px;
  padding: 0 var(--space-3);
  color: inherit;
  text-align: left;
  background: transparent;
  border: 0;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.flow__bar:hover {
  background: var(--surface-2);
}

.flow__bar:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: -2px;
}

/* "流程"标记：中性软底 + ink-3，不用主色（它不是主操作） */
.flow__icon {
  flex: 0 0 auto;
  padding: 0 6px;
  color: var(--ink-3);
  font-size: var(--text-micro);
  font-weight: var(--weight-semibold);
  line-height: 17px;
  letter-spacing: 0.02em;
  background: var(--surface-2);
  border-radius: var(--radius-xs);
}

/* 单行布局：标题与说明同排，说明占剩余宽度并**强制省略** */
.flow__why {
  display: flex;
  flex: 1 1 auto;
  gap: var(--space-2);
  align-items: baseline;
  min-width: 0;
}

.flow__name {
  flex: 0 0 auto;
  color: var(--ink-2);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
}

.flow__desc {
  overflow: hidden;
  flex: 1 1 auto;
  min-width: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  white-space: nowrap;
  text-overflow: ellipsis;
}

/* 备注在折叠态不占位：它是补充说明，展开后再看全（少一行噪音） */
.flow__note {
  display: none;
  color: var(--ink-4);
  font-size: var(--text-micro);
  white-space: nowrap;
}

.flow__toggle {
  flex: 0 0 auto;
  color: var(--accent);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
}

.flow__body {
  padding: 0 var(--space-3) var(--space-3);
}

/* 展开态：把备注放回来（折叠态它不占位，少一行噪音） */
.flow.is-open .flow__note {
  display: inline;
}

.flow__track {
  display: grid;
  gap: var(--space-3);
  padding: var(--space-3) 0 var(--space-2);
  margin: 0;
  overflow-x: auto;
  list-style: none;
  animation: pay-flow-in var(--dur-base) var(--ease-out) both;
}

/* 步骤卡：L2 凹陷 + 顶部编号圆标。编号是"这是第几步"的唯一强信号，
 * 所以它用主色实底；其余全部中性。 */
.flow__step {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
  padding: var(--space-3);
  background: var(--surface-2);
  border: 1px solid var(--border-soft);
  border-radius: var(--radius-md);
  transition: border-color var(--dur-fast) var(--ease-out);
}

.flow__step:hover {
  border-color: var(--border-strong);
}

.flow__head {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}

.flow__no {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  color: var(--on-accent);
  font-weight: var(--weight-bold);
  font-size: var(--text-micro);
  font-variant-numeric: tabular-nums;
  background: var(--accent);
  border-radius: 50%;
}

.flow__title {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-body-sm);
}

.flow__step-desc {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.flow__meta {
  margin: 0;
  font-size: var(--text-micro);
  line-height: 1.5;
}

.flow__meta--out {
  color: var(--ink-3);
}

.flow__meta--gate {
  color: var(--warn);
}

/* 行内标记（产出/卡点）：小号上标块，不带边框 */
.flow__tag {
  display: inline-block;
  margin-right: var(--space-1);
  padding: 0 4px;
  color: var(--ink-3);
  font-size: var(--text-micro);
  font-weight: var(--weight-semibold);
  background: var(--surface-1);
  border-radius: var(--radius-xs);
}

.flow__meta--gate .flow__tag {
  color: var(--warn);
  background: var(--warn-soft);
}

/* 箭头落在卡外侧，指向下一步；窄屏折行时无意义，隐藏 */
.flow__arrow {
  position: absolute;
  top: 50%;
  right: calc(var(--space-3) * -1 - 1px);
  color: var(--ink-4);
  font-size: 13px;
  pointer-events: none;
  translate: 0 -50%;
}

/* 最终达成：主色软底 + 左侧 3px 主色条（与 is-accent 卡片同一语言） */
.flow__goal {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  padding: var(--space-2) var(--space-3);
  margin-top: var(--space-2);
  background: var(--accent-soft);
  border-left: 3px solid var(--accent);
  border-radius: 0 var(--radius-sm) var(--radius-sm) 0;
}

.flow__goal-tag {
  flex: 0 0 auto;
  color: var(--accent);
  font-size: var(--text-micro);
  font-weight: var(--weight-bold);
  letter-spacing: 0.02em;
}

.flow__goal-text {
  color: var(--ink-2);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.flow__source {
  margin: var(--space-2) 0 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
}

@keyframes pay-flow-in {
  from {
    opacity: 0;
    transform: translate3d(0, -4px, 0);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

/*
 * 小屏（<=720px）：流程说明从"一行省略号"改为"可换行的两行摘要"。
 *
 * 为什么不能继续 nowrap + ellipsis：窄屏上单行剩余空间只剩几十像素，
 * 省略号会把说明压成"流程 渠道列表 平台接了…"，等于什么都没说；
 * 而它是这一页"为什么要有这个功能"的唯一解释，不该被裁掉。
 * 允许折行 + 限制两行，兼顾信息量与不占满屏。
 */
@media (width <= 720px) {
  .flow__why {
    flex-direction: column;
    gap: 2px;
    align-items: flex-start;
  }

  .flow__desc {
    display: -webkit-box;
    overflow: hidden;
    padding-right: 0;
    white-space: normal;
    overflow-wrap: anywhere;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
  }
}

@media (prefers-reduced-motion: reduce) {
  .flow__track {
    animation: none;
  }
}
</style>
