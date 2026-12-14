<script lang="ts">
/** 模块级自增，保证同页多个弹窗的 aria-labelledby 不撞。 */
let drawerSeq = 0
</script>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'

/**
 * 居中模态弹窗（基座）。
 *
 * 为什么是模态而不是右侧抽屉：抽屉把表单压在一列窄栏里，字段被迫左右挤、
 * 表头与操作区被截断；标准后台的增删改查应当「居中大弹窗 + 明确标头 +
 * 独立滚动正文 + 固定底栏」。本组件保留 `PayDrawer` 名称与 props 契约，
 * 既有 15 处调用零改动即可切换形态。
 *
 * 责任边界：只管壳（遮罩、宽度、焦点、Esc、焦点圈定），内容与取数仍在页面。
 */
const props = withDefaults(
  defineProps<{
    open: boolean
    title: string
    subtitle?: string
    /** sm 560 / md 860 / lg 1080 / xl 1320，实际再受视口宽度约束。 */
    width?: 'sm' | 'md' | 'lg' | 'xl'
  }>(),
  {
    subtitle: '',
    width: 'md'
  }
)

const emit = defineEmits<{ close: [] }>()

const titleId = `pay-modal-title-${(drawerSeq += 1)}`
const descId = `${titleId}-desc`
const panel = ref<HTMLElement | null>(null)
let lastFocused: HTMLElement | null = null

/**
 * 是否传送到 body。
 *
 * 页面入场动画常用 `transform: translateY(0)` + `animation-fill-mode: both`，
 * 结束后仍保留 transform，从而成为 `position: fixed` 的包含块——弹窗会被
 * 关进内容栏（变窄、位置错位）。检测祖先是否存在这类包含块，有则传送。
 * 没有包含块时不传送，保持组件层级可预测（也便于单测在 wrapper 内断言）。
 */
const anchor = ref<HTMLElement | null>(null)
const teleportToBody = ref(false)

function hasContainingBlockAncestor(start: HTMLElement | null): boolean {
  let node = start
  while (node && node !== document.body) {
    const style = getComputedStyle(node)
    const transform = style.transform
    const perspective = style.perspective
    const filter = style.filter
    const backdrop = style.backdropFilter
    if (
      (transform && transform !== 'none') ||
      (perspective && perspective !== 'none') ||
      (filter && filter !== 'none') ||
      (backdrop && backdrop !== 'none') ||
      (style.contain ?? '').includes('paint') ||
      (style.willChange ?? '').includes('transform')
    ) {
      return true
    }
    node = node.parentElement
  }
  return false
}

const hasSubtitle = computed(() => props.subtitle.trim().length > 0)

function close(): void {
  emit('close')
}

const FOCUSABLE =
  'a[href],button:not([disabled]),textarea:not([disabled]),input:not([disabled]),select:not([disabled]),[tabindex]:not([tabindex="-1"])'

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') {
    event.stopPropagation()
    close()
    return
  }
  // 焦点圈定：Tab 在弹窗内循环，避免键盘用户跑到被遮住的页面上。
  if (event.key !== 'Tab' || !panel.value) return
  const nodes = Array.from(panel.value.querySelectorAll<HTMLElement>(FOCUSABLE)).filter(
    (node) => node.offsetParent !== null || node === document.activeElement
  )
  if (nodes.length === 0) {
    event.preventDefault()
    panel.value.focus()
    return
  }
  const first = nodes[0]
  const last = nodes[nodes.length - 1]
  if (!first || !last) {
    event.preventDefault()
    panel.value.focus()
    return
  }
  const active = document.activeElement
  if (event.shiftKey && (active === first || active === panel.value)) {
    event.preventDefault()
    last.focus()
  } else if (!event.shiftKey && active === last) {
    event.preventDefault()
    first.focus()
  }
}

function release(): void {
  document.removeEventListener('keydown', onKeydown)
  document.body.style.removeProperty('overflow')
  lastFocused?.focus?.()
  lastFocused = null
}

watch(
  () => props.open,
  async (open) => {
    if (open) {
      const anchorEl = anchor.value
      teleportToBody.value = hasContainingBlockAncestor(anchorEl?.parentElement ?? null)
      lastFocused = document.activeElement instanceof HTMLElement ? document.activeElement : null
      document.addEventListener('keydown', onKeydown)
      document.body.style.setProperty('overflow', 'hidden')
      await nextTick()
      panel.value?.focus()
      return
    }
    release()
  },
  { immediate: true }
)

onBeforeUnmount(() => {
  if (props.open) release()
})
</script>

<template>
  <!-- 探测挂载点：页面容器可能带 transform/backdrop-filter，会创建包含块，
       导致 position:fixed 被"关"在内容栏里（弹窗变窄、位置错位）。 -->
  <span ref="anchor" class="pay-modal__anchor" aria-hidden="true" />
  <Teleport to="body" :disabled="!teleportToBody">
    <div v-if="open" class="pay-modal">
    <div class="pay-modal__scrim" aria-hidden="true" @click="close" />
    <section
      ref="panel"
      class="pay-modal__panel"
      :class="`is-${width}`"
      role="dialog"
      aria-modal="true"
      :aria-labelledby="titleId"
      :aria-describedby="hasSubtitle ? descId : undefined"
      tabindex="-1"
    >
      <header class="pay-modal__head">
        <div class="pay-modal__heading">
          <h2 :id="titleId" class="pay-modal__title">{{ title }}</h2>
          <p v-if="hasSubtitle" :id="descId" class="pay-modal__subtitle">{{ subtitle }}</p>
        </div>
        <div class="pay-modal__head-actions">
          <slot name="actions" />
          <button type="button" class="pay-modal__close" aria-label="关闭" @click="close">
            <svg viewBox="0 0 16 16" width="16" height="16" aria-hidden="true">
              <path
                d="M3.5 3.5l9 9m0-9l-9 9"
                fill="none"
                stroke="currentColor"
                stroke-width="1.4"
                stroke-linecap="round"
              />
            </svg>
          </button>
        </div>
      </header>
      <div class="pay-modal__body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="pay-modal__foot">
        <slot name="footer" />
      </footer>
    </section>
    </div>
  </Teleport>
</template>

<style scoped>
.pay-modal__anchor {
  display: none;
}

.pay-modal {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-8) var(--space-6);
}

.pay-modal__scrim {
  position: absolute;
  inset: 0;
  background: var(--scrim);
  backdrop-filter: blur(4px);
  animation: pay-modal-fade var(--dur-base) var(--ease-out);
}

.pay-modal__panel {
  position: relative;
  display: flex;
  flex-direction: column;
  width: min(860px, 100%);
  max-height: min(88dvh, 100%);
  overflow: hidden;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-3);
  animation: pay-modal-in var(--dur-base) var(--ease-out);
}

/* 顶沿 2px 品牌渐变：与侧栏顶沿同一品牌信号 */
.pay-modal__panel::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 2px;
  content: '';
  background: var(--brand-gradient);
}

.pay-modal__panel.is-sm {
  width: min(560px, 100%);
}

.pay-modal__panel.is-md {
  width: min(860px, 100%);
}

.pay-modal__panel.is-lg {
  width: min(1080px, 100%);
}

.pay-modal__panel.is-xl {
  width: min(1320px, 100%);
}

.pay-modal__panel:focus-visible {
  outline: none;
}

.pay-modal__head {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  padding: var(--space-4) var(--space-6);
  background: var(--panel);
  border-bottom: 1px solid var(--border);
}

.pay-modal__heading {
  min-width: 0;
}

.pay-modal__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: 18px;
  letter-spacing: -0.01em;
  line-height: 1.4;
}

.pay-modal__subtitle {
  margin: 4px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
  word-break: break-word;
}

.pay-modal__head-actions {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  align-items: center;
}

.pay-modal__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  color: var(--ink-3);
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-modal__close:hover {
  color: var(--ink-1);
  background: var(--panel-2);
}

/* 正文独立滚动：标头与底栏始终可见，表单再长也不会把操作区顶走 */
.pay-modal__body {
  flex: 1;
  padding: var(--space-4) var(--space-6) var(--space-6);
  overflow-y: auto;
  background: var(--panel);
}

/* 弹窗内的表单卡去掉二次描边，避免"弹窗里再套一个框" */
.pay-modal__body :deep(.create),
.pay-modal__body :deep(.form),
.pay-modal__body :deep(.glass-card),
.pay-modal__body :deep(.glass-panel) {
  padding: 0;
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  backdrop-filter: none;
}

/* 正文网格：窄屏一列、常规两列、宽屏三列，字段不再被挤成细条 */
.pay-modal__body :deep(.grid),
.pay-modal__body :deep(.form-grid) {
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
}

.pay-modal__body :deep(.actions) {
  padding-top: var(--space-2);
}

.pay-modal__foot {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  justify-content: flex-end;
  padding: var(--space-3) var(--space-6);
  padding-bottom: max(var(--space-3), env(safe-area-inset-bottom));
  background: var(--panel-2);
  border-top: 1px solid var(--border);
}

@keyframes pay-modal-fade {
  from {
    opacity: 0;
  }

  to {
    opacity: 1;
  }
}

@keyframes pay-modal-in {
  from {
    opacity: 0;
    transform: translate3d(0, 12px, 0) scale(0.985);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

/* 小屏：几乎全屏，留 12px 呼吸，标头与底栏仍固定 */
@media (width <= 767px) {
  .pay-modal {
    padding: var(--space-3);
  }

  .pay-modal__panel {
    width: 100%;
    max-height: calc(100dvh - var(--space-6));
    border-radius: var(--radius-lg);
  }

  .pay-modal__head,
  .pay-modal__body,
  .pay-modal__foot {
    padding-right: var(--space-4);
    padding-left: var(--space-4);
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-modal__panel,
  .pay-modal__scrim {
    animation: none;
  }
}
</style>
