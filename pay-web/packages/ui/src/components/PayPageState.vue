<script setup lang="ts">
import { computed } from 'vue'
import { PAY_EMPTY_SCENE_DEFAULT_PAGE, PAY_PAGE_STATE_TEXT, emptyStateText } from '../state-text'
import type { EmptyScene } from '../state-text'
import type { PayPageStateValue } from '../types'
import PayEmptyArt from './PayEmptyArt.vue'

/**
 * 五态占位组件（F11 §6.3）。
 *
 * 页面只传状态与文案，不各写一套空态/错态；错误态必须给可执行动作。
 * 五种状态视觉上必须可区分：骨架 / 空说明 / 错因+重试 / 无权限 / 只读条。
 */
const props = withDefaults(
  defineProps<{
    state: PayPageStateValue
    title?: string
    description?: string
    retryText?: string
    /** card：独立出现在页面里（首页/详情）；plain：已嵌在表格等容器内。 */
    surface?: 'card' | 'plain'
    /** 空态/错误态是否配线稿；列表页默认不开，页面级空态才开。 */
    art?: boolean
    /**
     * 空态成因（仅 `state === 'empty'` 生效）。
     *
     * 传了就按该场景取文案；`title`/`description` 仍可逐项覆盖。
     * 不传时用 `noData`——整页为空时成因未知，不替用户断言是筛选造成的。
     */
    emptyScene?: EmptyScene
  }>(),
  {
    title: '',
    description: '',
    retryText: '重试',
    surface: 'card',
    art: false,
    emptyScene: PAY_EMPTY_SCENE_DEFAULT_PAGE
  }
)

const emit = defineEmits<{ retry: [] }>()

/** 空态文案：按场景取，页面传的 title/description 逐项优先。 */
const emptyView = computed(() => emptyStateText(props.emptyScene))

const heading = computed(() => {
  if (props.title) return props.title
  // 空态用场景标题——它才说明"为什么空"；五态表里的 empty 只是兜底短标题。
  return props.state === 'empty' ? emptyView.value.title : PAY_PAGE_STATE_TEXT[props.state]
})
const detail = computed(() => {
  if (props.description) return props.description
  return props.state === 'empty' ? emptyView.value.description : ''
})
</script>

<template>
  <div class="pay-page-state" :class="`is-${surface}`" :data-state="state">
    <div v-if="state === 'loading'" class="pay-page-state__loading" role="status">
      <span class="pay-page-state__skeleton" aria-hidden="true" />
      <span class="pay-page-state__skeleton is-short" aria-hidden="true" />
      <span class="pay-page-state__skeleton is-shorter" aria-hidden="true" />
      <p class="pay-page-state__text">{{ heading }}</p>
    </div>

    <div v-else-if="state === 'empty'" class="pay-page-state__block">
      <PayEmptyArt v-if="art" variant="search" />
      <span v-else class="pay-page-state__glyph" aria-hidden="true">空</span>
      <strong class="pay-page-state__heading">{{ heading }}</strong>
      <p class="pay-page-state__text">
        {{ detail }}
      </p>
    </div>

    <div v-else-if="state === 'readonly'" class="pay-page-state__block is-readonly">
      <strong class="pay-page-state__heading">{{ heading }}</strong>
      <span v-if="detail" class="pay-page-state__text">{{ detail }}</span>
    </div>

    <div v-else-if="state === 'forbidden'" class="pay-page-state__block">
      <span class="pay-page-state__glyph" aria-hidden="true">禁</span>
      <strong class="pay-page-state__heading">{{ heading }}</strong>
      <p class="pay-page-state__text">{{ detail || '当前账号没有该页面的数据权限。' }}</p>
    </div>

    <div v-else class="pay-page-state__block">
      <PayEmptyArt v-if="art" variant="error" />
      <strong class="pay-page-state__heading is-error">{{ heading }}</strong>
      <p v-if="detail" class="pay-page-state__text">{{ detail }}</p>
      <button type="button" class="pay-page-state__retry" @click="emit('retry')">
        {{ retryText }}
      </button>
    </div>
  </div>
</template>

<style scoped>
/* ── 五态占位：五种状态必须"一眼可分"，靠结构差异而非只换文案 ────────
 * loading   骨架条（3 行递减 + 微光扫过）
 * empty     40px 圆形字标 + 标题 + 说明（可选线稿）
 * error     红色标题 + 说明 + 实心"重试"
 * forbidden 灰底"禁"字标 + 无动作（不该给越权者任何按钮）
 * readonly  横向条：左色条 + 一行说明（占用高度最小） */
.pay-page-state {
  display: flex;
  min-height: 200px;
  align-items: center;
  justify-content: center;
  padding: var(--space-7) var(--space-6);
}

/* card：独立出现在页面里，所以自带 L1 卡片皮肤；plain 只当容器 */
.pay-page-state.is-card {
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

/* ── loading：骨架条 ───────────────────────────────────────
 * 微光只用 transform 横向扫过（不改 background-position，避免每帧重绘）。
 * 宽度递减 100% → 86% → 64%，模拟"标题 / 段落 / 短行"的真实文本块。 */
.pay-page-state__loading {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  width: 100%;
  max-width: 560px;
}

.pay-page-state__skeleton {
  position: relative;
  display: block;
  height: 12px;
  overflow: hidden;
  background: var(--surface-2);
  border-radius: var(--radius-xs);
}

.pay-page-state__skeleton::after {
  position: absolute;
  inset: 0;
  content: '';
  background: linear-gradient(90deg, transparent 0%, var(--accent-soft) 50%, transparent 100%);
  animation: pay-shimmer 1.4s var(--ease-in-out) infinite;
}

.pay-page-state__skeleton.is-short {
  width: 86%;
}

.pay-page-state__skeleton.is-shorter {
  width: 64%;
}

.pay-page-state__block {
  max-width: 420px;
  text-align: center;
}

/* 字标：40px 圆形，软底 + 主色字。空态与无权限共用形状、
 * 靠字符（空/禁）与配色区分，避免引入第二套插图语言。 */
.pay-page-state__glyph {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  margin-bottom: var(--space-3);
  color: var(--accent);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label);
  background: var(--accent-soft);
  border-radius: var(--radius-pill);
}

.pay-page-state[data-state='forbidden'] .pay-page-state__glyph {
  color: var(--ink-3);
  background: var(--surface-2);
}

.pay-page-state__heading {
  display: block;
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-body);
  line-height: 1.5;
}

.pay-page-state__heading.is-error {
  color: var(--down);
}

.pay-page-state__text {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}

.pay-page-state__loading .pay-page-state__text {
  margin: var(--space-1) 0 0;
  font-size: var(--text-label-sm);
}

/* readonly 是"提醒条"而不是"无内容"，不该占满 200px 高度 */
.pay-page-state[data-state='readonly'] {
  min-height: 0;
  padding: 0;
}

/* readonly：横向一行，占用高度最小 */
.pay-page-state__block.is-readonly {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  max-width: none;
  padding: var(--space-2) var(--space-3);
  color: var(--warn);
  text-align: left;
  background: var(--warn-soft);
  border-left: 3px solid var(--warn);
  border-radius: var(--radius-sm);
}

.pay-page-state__block.is-readonly .pay-page-state__heading {
  flex: 0 0 auto;
  color: var(--warn);
  font-size: var(--text-label);
}

.pay-page-state__block.is-readonly .pay-page-state__text {
  margin: 0;
  color: var(--warn);
  font-size: var(--text-label);
}

/* 重试：错误态必须给可执行动作，且是唯一实心按钮 */
.pay-page-state__retry {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 34px;
  margin-top: var(--space-4);
  padding: 0 var(--space-5);
  color: var(--on-accent);
  font-family: inherit;
  font-weight: var(--weight-semibold);
  font-size: var(--text-label);
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 0;
  border-radius: var(--radius-sm);
  box-shadow:
    var(--shadow-1),
    inset 0 1px 0 var(--sheen);
  cursor: pointer;
  transition:
    filter var(--dur-fast) var(--ease-out),
    transform var(--dur-fast) var(--ease-spring),
    box-shadow var(--dur-base) var(--ease-out);
}

.pay-page-state__retry:hover {
  filter: brightness(1.05);
  box-shadow:
    var(--shadow-glow),
    inset 0 1px 0 var(--sheen-strong);
  transform: translateY(-1px);
}

.pay-page-state__retry:active {
  transform: scale(0.985);
}

.pay-page-state__retry:focus-visible {
  outline: none;
  box-shadow: var(--ring-focus);
}

@media (prefers-reduced-motion: reduce) {
  .pay-page-state__skeleton::after {
    animation: none;
  }

  .pay-page-state__retry:hover,
  .pay-page-state__retry:active {
    transform: none;
  }
}
</style>
