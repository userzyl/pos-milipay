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
.pay-page-state {
  display: flex;
  min-height: 200px;
  align-items: center;
  justify-content: center;
  padding: 28px 24px;
}

.pay-page-state.is-card {
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--glass-shadow),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.3);
}

.pay-page-state__loading {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: 100%;
  max-width: 560px;
}

.pay-page-state__skeleton {
  display: block;
  height: 14px;
  background: linear-gradient(
    90deg,
    var(--panel-2) 0%,
    var(--accent-soft) 50%,
    var(--panel-2) 100%
  );
  background-size: 200% 100%;
  border-radius: var(--radius-xs);
  animation: pay-page-state-shimmer 1.4s ease-in-out infinite;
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

.pay-page-state__block.is-readonly {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--warn);
}

.pay-page-state__glyph {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  margin-bottom: 12px;
  color: var(--accent);
  font-size: 13px;
  background: var(--accent-soft);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
  box-shadow: inset 0 1px 0 var(--glass-border);
}

.pay-page-state__heading {
  display: block;
  color: var(--ink-1);
  font-weight: 600;
  font-size: 14px;
}

.pay-page-state__heading.is-error {
  color: var(--down);
}

.pay-page-state__text {
  margin: 8px 0 0;
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.7;
}

.pay-page-state__loading .pay-page-state__text {
  margin: 2px 0 0;
  font-size: 12px;
}

.pay-page-state__retry {
  margin-top: 16px;
  padding: 6px 18px;
  color: var(--on-accent);
  font-family: inherit;
  font-weight: 600;
  font-size: 12px;
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 0;
  border-radius: var(--radius-pill);
  box-shadow: 0 10px 22px var(--accent-soft);
  cursor: pointer;
  transition:
    filter var(--dur-fast) var(--ease-out),
    transform var(--dur-fast) var(--ease-out);
}

.pay-page-state__retry:hover {
  filter: brightness(1.08);
  transform: translateY(-1px);
}

.pay-page-state__retry:active {
  transform: scale(0.97);
}

@keyframes pay-page-state-shimmer {
  0% {
    background-position: 100% 0;
  }

  100% {
    background-position: -100% 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-page-state__skeleton {
    animation: none;
  }
}
</style>
