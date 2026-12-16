<script setup lang="ts">
import { computed, nextTick, onMounted, onUpdated, ref, watch } from 'vue'
/**
 * 查询区基座（F12 §3.4）。
 *
 * 页面只放筛选项；查询/重置按钮与 `@submit.prevent` 由本组件统一处理，
 * 避免原生提交导致整页刷新丢状态。
 */
const props = withDefaults(
  defineProps<{
    loading?: boolean
    submitText?: string
    resetText?: string
    /**
     * 字段多时开启「更多筛选」折叠（日志页有 10 个字段）。
     *
     * 为什么需要它：窄屏上 10 个字段会排成 4–5 行，把表格挤到首屏之外——
     * 用户来这页是为了看结果，不是看筛选框。开启后默认只显示前 `primaryCount` 个
     * （最常用的几个），其余收进「更多筛选」，展开状态在本次会话内记住。
     *
     * 实现方式：用 CSS 只显示前 N 个字段，不要求页面改插槽结构 ——
     * 页面里字段的 DOM 顺序本来就是按重要性排的，直接按位置截断最省事且不破坏既有调用。
     */
    collapsible?: boolean
    /** 折叠时默认显示的字段数（按插槽内 DOM 顺序取前 N 个）。 */
    primaryCount?: number
  }>(),
  {
    loading: false,
    submitText: '查询',
    resetText: '重置',
    collapsible: false,
    primaryCount: 4
  }
)

/**
 * 展开状态：默认折叠。
 * 记住展开与否的意义在于——用户一旦点开"更多筛选"并填了几个字段，
 * 查询后页面若把它收回去，他会以为筛选条件丢了。
 */
const expanded = ref(false)

const emit = defineEmits<{ search: []; reset: [] }>()

const hasExtra = computed(() => props.collapsible)

/**
 * 字段容器引用：折叠靠给多余的直接子元素打 `is-overflow` 类实现。
 *
 * 为什么不用纯 CSS：`nth-child(n + var(--primary-count))` 是**无效选择器**
 * （CSS 选择器在解析期求值，`var()` 在计算期才有值），整条规则会被丢弃。
 * 用 JS 打标既能真正生效，也让"显示前 N 个"只有 `primaryCount` 一个真相源。
 */
const fieldsEl = ref<HTMLElement | null>(null)

function markOverflowFields(): void {
  const root = fieldsEl.value
  if (!root) return
  const children = Array.from(root.children) as HTMLElement[]
  const limit = props.collapsible ? props.primaryCount : children.length
  children.forEach((child, index) => {
    child.classList.toggle('is-overflow', index >= limit)
  })
}

onMounted(() => {
  void nextTick(markOverflowFields)
})
onUpdated(() => {
  markOverflowFields()
})
watch(
  () => [props.collapsible, props.primaryCount] as const,
  () => void nextTick(markOverflowFields)
)
</script>

<template>
  <form class="pay-query-form" @submit.prevent="emit('search')">
    <div
      ref="fieldsEl"
      class="pay-query-form__fields"
      :class="{ 'is-collapsible': hasExtra, 'is-expanded': expanded }"
    >
      <slot />
    </div>
    <div class="pay-query-form__actions">
      <button
        v-if="hasExtra"
        type="button"
        class="pay-query-form__more"
        :aria-expanded="expanded"
        @click="expanded = !expanded"
      >
        {{ expanded ? '收起筛选' : '更多筛选' }}
      </button>
      <button type="submit" class="pay-query-form__submit" :disabled="loading">
        {{ submitText }}
      </button>
      <button type="button" class="pay-query-form__reset" @click="emit('reset')">
        {{ resetText }}
      </button>
    </div>
  </form>
</template>

<style scoped>
/* ── 筛选区：L1 卡片但不抢戏 —— 无阴影、只有 1px 细线，视觉权重低于表格 ──
 * 理由：筛选是"上一层动作"，表格是"要读的结果"；两者同权重会让人先看错地方。
 * 字段区与动作区之间用 1px 竖分隔线，而不是间距差 —— 对齐才有秩序感。 */
.pay-query-form {
  display: flex;
  gap: var(--space-4);
  align-items: flex-end;
  justify-content: space-between;
  padding: var(--space-3) var(--space-4);
  margin-bottom: var(--space-3);
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  transition: border-color var(--dur-fast) var(--ease-out);
}

/* 字段获得焦点时整块边框微微加深：让"正在填哪个区"有整体反馈 */
.pay-query-form:focus-within {
  border-color: var(--border-strong);
}

.pay-query-form__fields {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-3);
  align-items: flex-end;
  min-width: 0;
}

.pay-query-form__actions {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  align-items: center;
  padding-left: var(--space-4);
  border-left: 1px solid var(--border);
}

.pay-query-form__submit,
.pay-query-form__reset {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 36px;
  padding: 0 var(--space-4);
  font-family: inherit;
  font-weight: var(--weight-semibold);
  font-size: var(--text-label);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    filter var(--dur-fast) var(--ease-out),
    transform var(--dur-fast) var(--ease-spring),
    box-shadow var(--dur-base) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

/* 主按钮：实色 + 顶部 1px 高光，与 .button 完全同构（避免两套按钮语言） */
.pay-query-form__submit {
  color: var(--on-accent);
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 1px solid transparent;
  box-shadow:
    var(--shadow-1),
    inset 0 1px 0 var(--sheen);
}

.pay-query-form__submit:disabled {
  box-shadow: none;
  cursor: not-allowed;
  filter: saturate(0.4);
  opacity: 0.5;
}

.pay-query-form__submit:focus-visible {
  outline: none;
  box-shadow:
    var(--ring-focus),
    inset 0 1px 0 var(--sheen);
}

.pay-query-form__submit:hover:not(:disabled) {
  filter: brightness(1.05);
  box-shadow:
    var(--shadow-glow),
    inset 0 1px 0 var(--sheen-strong);
  transform: translateY(-1px);
}

.pay-query-form__submit:active:not(:disabled) {
  filter: brightness(0.97);
  transform: translateY(0) scale(0.985);
}

/* 重置：次级按钮。默认只有细线，hover 才染主色边框 —— 不抢主按钮 */
.pay-query-form__reset {
  color: var(--ink-2);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  box-shadow: var(--shadow-1);
}

.pay-query-form__reset:hover {
  color: var(--accent);
  border-color: var(--accent);
  box-shadow: var(--shadow-2);
}

.pay-query-form__reset:active {
  transform: scale(0.985);
}

.pay-query-form__reset:focus-visible {
  outline: none;
  box-shadow: var(--ring-focus);
}

@media (width <= 720px) {
  .pay-query-form {
    flex-direction: column;
    align-items: stretch;
  }

  .pay-query-form__actions {
    justify-content: flex-end;
    padding-top: var(--space-3);
    padding-left: 0;
    border-top: 1px solid var(--border);
    border-left: 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-query-form__submit:hover:not(:disabled),
  .pay-query-form__submit:active:not(:disabled),
  .pay-query-form__reset:active {
    transform: none;
  }
}

/* ── 「更多筛选」折叠 ───────────────────────────────────────────────
 * 折叠时只显示前 N 个字段。
 *
 * ## 为什么用 JS 打隐藏标记，而不是纯 CSS
 *
 * 直觉写法是 `> :nth-child(n + var(--primary-count) + 1) { display: none }`，
 * 但 **CSS 的 `nth-child` 不接受 `var()`**（选择器在解析期求值，变量在计算期才有值）。
 * 浏览器会整条规则丢弃 —— 表现是"写了但完全不生效"，且 stylelint 也报 `selector-no-invalid`。
 *
 * 所以改成：组件在渲染后给第 N 个之后的直接子元素加 `is-overflow` 类。
 * 这样 `primaryCount` 仍然只有一处定义（prop），且真的生效、可被单测断言。
 */
.pay-query-form__fields.is-collapsible:not(.is-expanded) > .is-overflow {
  display: none;
}

/* 展开状态下也不无限拉长：字段区最多两行，超出部分由字段自己换行承接 */
.pay-query-form__fields.is-expanded {
  max-height: 40vh;
  overflow-y: auto;
}

.pay-query-form__more {
  display: inline-flex;
  align-items: center;
  height: 36px;
  padding: 0 var(--space-3);
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  font-weight: var(--weight-medium);
  white-space: nowrap;
  background: transparent;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.pay-query-form__more:hover {
  color: var(--ink-1);
  border-color: var(--border-strong);
}

.pay-query-form__more:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 1px;
}
</style>
