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
  <section class="flow" :aria-label="`${doc.title} 业务流程图`">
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
.flow {
  margin: 0 0 var(--space-4);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  background: var(--glass-bg);
  overflow: hidden;
  box-shadow:
    var(--shadow-1),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(14px) saturate(1.3);
  transition: border-color var(--dur-fast) var(--ease-out);
}

.flow:hover {
  border-color: var(--border-strong);
}

.flow__bar {
  display: flex;
  width: 100%;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3);
  border: 0;
  background: transparent;
  color: inherit;
  text-align: left;
  cursor: pointer;
}

.flow__bar:hover {
  background: var(--accent-soft);
}

.flow__bar:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: -2px;
}

.flow__icon {
  flex: 0 0 auto;
  padding: 2px var(--space-2);
  border-radius: var(--radius-pill);
  background: var(--accent-soft);
  color: var(--accent);
  font-size: var(--text-caption);
  font-weight: 600;
  letter-spacing: 0.02em;
}

.flow__why {
  display: flex;
  flex: 1 1 auto;
  flex-wrap: wrap;
  align-items: baseline;
  gap: var(--space-2);
  min-width: 0;
}

.flow__name {
  font-size: var(--text-body);
  font-weight: 600;
  color: var(--ink-1);
}

.flow__desc {
  font-size: var(--text-label);
  color: var(--ink-3);
}

/* 与页面自身步骤条（如入驻六步）区分开，避免读者以为是两套操作流程 */
.flow__note {
  padding: 0 6px;
  border-radius: var(--radius-xs);
  background: var(--panel-2);
  color: var(--ink-3);
  font-size: var(--text-caption);
  white-space: nowrap;
}

.flow__toggle {
  flex: 0 0 auto;
  font-size: var(--text-label);
  color: var(--accent);
  font-weight: 600;
}

.flow__body {
  padding: 0 var(--space-3) var(--space-3);
}

.flow__track {
  display: grid;
  gap: var(--space-3);
  margin: 0;
  padding: var(--space-2) 0 var(--space-1);
  list-style: none;
  overflow-x: auto;
  padding-bottom: var(--space-1);
}

.flow__step {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  padding: var(--space-3);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--panel-2);
  min-width: 0;
}

.flow__head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.flow__no {
  display: inline-flex;
  flex: 0 0 auto;
  width: 22px;
  height: 22px;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: var(--accent);
  color: var(--on-accent);
  font-size: var(--text-caption);
  font-weight: 700;
}

.flow__title {
  font-size: var(--text-body);
  font-weight: 600;
}

.flow__step-desc {
  margin: 0;
  font-size: var(--text-label);
  line-height: 1.6;
  color: var(--ink-2);
}

.flow__meta {
  margin: 0;
  font-size: var(--text-caption);
  line-height: 1.5;
}

.flow__meta--out {
  color: var(--ink-3);
}

.flow__meta--gate {
  color: var(--warn);
}

.flow__tag {
  display: inline-block;
  margin-right: var(--space-1);
  padding: 0 4px;
  border-radius: var(--radius-xs);
  background: var(--accent-soft);
  color: var(--accent);
  font-size: var(--text-caption);
  font-weight: 600;
}

.flow__meta--gate .flow__tag {
  background: var(--warn-soft);
  color: var(--warn);
}

/* 箭头放在卡片右侧外沿，指向下一步；窄屏折行时隐藏，避免指错方向 */
.flow__arrow {
  position: absolute;
  top: 50%;
  right: calc(var(--space-3) * -1 - 2px);
  translate: 0 -50%;
  font-size: 14px;
  color: var(--accent);
  pointer-events: none;
}

.flow__goal {
  display: flex;
  align-items: baseline;
  gap: var(--space-2);
  margin-top: var(--space-3);
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-sm);
  background: var(--accent-soft);
}

.flow__goal-tag {
  flex: 0 0 auto;
  font-size: var(--text-caption);
  font-weight: 700;
  color: var(--accent);
}

.flow__goal-text {
  font-size: var(--text-label);
  line-height: 1.6;
}

.flow__source {
  margin: var(--space-2) 0 0;
  font-size: var(--text-caption);
  color: var(--ink-3);
}

@media (width <= 720px) {
  .flow__why {
    flex-direction: column;
    gap: 2px;
  }
}
</style>
