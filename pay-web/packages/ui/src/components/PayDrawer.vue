<script lang="ts">
/** 模块级自增，保证同页多个弹窗的 aria-labelledby 不撞。 */
let drawerSeq = 0
</script>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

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

const emit = defineEmits<{ close: []; 'update:open': [open: boolean] }>()

/**
 * 弹窗尺寸档位。
 *
 * 为什么要让用户在弹窗内切尺寸（而不是打开时定死）：
 * 「新建/编辑」表单的字段数差异很大（3 个 vs 30 个），同一个档位不可能都合适。
 * 打开时定死意味着用户要么看一列挤到底，要么为了一个大表单把**所有**弹窗都设大。
 * 让用户按当前这个弹窗临时放大，才符合实际使用。
 *
 * `standard` 继承调用方传入的 `width`（sm/md/lg/xl），
 * `wide` = 视口 90%，`full` = 100vw × 100vh。
 */
type DialogSize = 'standard' | 'wide' | 'full'
const SIZE_KEY = 'pos-web:dialog-size'
const SIZE_CYCLE: readonly DialogSize[] = ['standard', 'wide', 'full']
const SIZE_LABEL: Record<DialogSize, string> = {
  standard: '标准',
  wide: '宽',
  full: '全屏'
}

/**
 * 记住用户上次的选择。
 *
 * 理由：一个人的显示器尺寸是稳定的。每次打开都要手动点一次放大是重复劳动，
 * 而"记住上次"把这件事变成一次性设置。读不到（隐私模式/无痕）就退回标准。
 */
function readStoredSize(): DialogSize {
  try {
    const raw = localStorage.getItem(SIZE_KEY)
    if (raw === 'standard' || raw === 'wide' || raw === 'full') return raw
  } catch {
    /* 存储不可用（无痕/被禁）：退回默认，不影响功能 */
  }
  return 'standard'
}

const size = ref<DialogSize>(readStoredSize())

/**
 * 视口宽度跟踪：< 768px 时隐藏尺寸按钮。
 * 小屏上一个弹窗已经接近满宽，再切"宽/全屏"没有区别，留着只是噪音。
 */
const viewportWidth = ref(typeof window === 'undefined' ? 1440 : window.innerWidth)
function onResize(): void {
  viewportWidth.value = window.innerWidth
}
const showSizeToggle = computed(() => viewportWidth.value >= 768)
const isFull = computed(() => size.value === 'full')

function cycleSize(): void {
  const index = SIZE_CYCLE.indexOf(size.value)
  const next = SIZE_CYCLE[(index + 1) % SIZE_CYCLE.length] ?? 'standard'
  size.value = next
  try {
    localStorage.setItem(SIZE_KEY, next)
  } catch {
    /* 存不进就算了，本次会话内仍生效 */
  }
  // 尺寸切换后焦点可能被挡住的元素不再可见，把焦点还给面板，避免 Tab 顺序错乱
  void nextTick(() => panel.value?.focus())
}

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
  emit('update:open', false)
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

/** 上一次的 open 值：用于区分"首次挂载"与"真正的关闭动作"。 */
let wasOpen = false

watch(
  () => props.open,
  async (open) => {
    if (open) {
      /*
       * 关闭时已重置为 standard（见下），这里不再重复。
       * 为什么不在这里也重置：若用户上次选了"宽"，重开时应当沿用 —— 那正是持久化的意义。
       * 只有"全屏"是例外：它是针对某一次大表单的临时放大，不该让下次打开也变成全屏。
       */
      const anchorEl = anchor.value
      teleportToBody.value = hasContainingBlockAncestor(anchorEl?.parentElement ?? null)
      lastFocused = document.activeElement instanceof HTMLElement ? document.activeElement : null
      document.addEventListener('keydown', onKeydown)
      document.body.style.setProperty('overflow', 'hidden')
      await nextTick()
      panel.value?.focus()
      wasOpen = open
      return
    }

    /*
     * 关闭时把「全屏」降回「标准」。
     *
     * 全屏是针对某一次大表单的临时动作。若下次打开还是全屏，
     * 用户会以为界面坏了（尤其当他忘了自己点过）。
     * 「宽」保留 —— 它更像稳定的偏好而非一次性动作，这正是持久化的价值。
     */
    /*
     * 注意 `wasOpen` 判断：`immediate: true` 让这个 watch 在**挂载时**以
     * `open === false` 执行一次。若不判断，首次挂载就会把持久化里的「全屏」清掉
     * （实测踩过：设了 full 打开却得到 standard）。
     * 只有"打开过 → 关闭"这次真正的状态转换才重置。
     */
    if (wasOpen && size.value === 'full') {
      size.value = 'standard'
      try {
        localStorage.setItem(SIZE_KEY, 'standard')
      } catch {
        /* 存不进不影响本次会话 */
      }
    }
    wasOpen = open

    release()
  },
  { immediate: true }
)

onMounted(() => {
  window.addEventListener('resize', onResize, { passive: true })
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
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
      :class="[`is-${width}`, `is-size-${size}`]"
      :data-dialog-size="size"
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
          <!--
            尺寸切换：三档循环（标准 → 宽 → 全屏）。
            放在关闭按钮左侧 —— 它属于"弹窗自身的显示控制"，与页面业务动作
            （slot actions）不是一类，靠右贴边能让两者一眼分开。
            小屏隐藏：此时"宽/全屏"与标准无实质差别，留着只是噪音。
          -->
          <button
            v-if="showSizeToggle"
            type="button"
            class="pay-modal__size"
            :aria-label="`切换弹窗尺寸（当前${SIZE_LABEL[size]}）`"
            :aria-pressed="isFull"
            :title="`切换尺寸：当前 ${SIZE_LABEL[size]}`"
            @click="cycleSize"
          >
            <span class="pay-modal__size-text">{{ SIZE_LABEL[size] }}</span>
            <!-- 图标随档位变化：标准=对角箭头、宽=横向箭头、全屏=收起箭头 -->
            <svg viewBox="0 0 16 16" width="14" height="14" aria-hidden="true">
              <g v-if="size === 'standard'" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round">
                <path d="M6 2H2v4M10 14h4v-4M2 2l4.5 4.5M14 14l-4.5-4.5" />
              </g>
              <g v-else-if="size === 'wide'" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round">
                <path d="M2 8h12M2 8l3-3M2 8l3 3M14 8l-3-3M14 8l-3 3" />
              </g>
              <g v-else fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round">
                <path d="M9.5 6.5L14 2M14 2h-4M14 2v4M6.5 9.5L2 14M2 14h4M2 14v-4" />
              </g>
            </svg>
          </button>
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

/* ── 第 1 层：遮罩。42% 压暗 + 3px 模糊，让底层"退后"但仍可辨认位置 ──
 * 不用更重的遮罩：后台弹窗常需边看列表边填表，全黑会让人失去上下文。 */
.pay-modal__scrim {
  position: absolute;
  inset: 0;
  background: var(--scrim);
  backdrop-filter: blur(3px);
  animation: pay-modal-fade var(--dur-base) var(--ease-out) both;
}

/* ── 第 2 层：面板。L3 表面 + shadow-4 + 1px 反相细线 ─────────────
 * 三件套叠出景深：外阴影（投影）、内高光（顶沿受光）、细线（与遮罩切开）。
 * 进场：从 0.97 缩放到 1 + 下移 8px 归位，300ms 弹性曲线（不反弹过头）。 */
.pay-modal__panel {
  position: relative;
  display: flex;
  flex-direction: column;
  width: min(860px, 100%);
  max-height: min(88dvh, 100%);
  overflow: hidden;
  background: var(--surface-3);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow:
    var(--shadow-4),
    0 0 0 1px var(--border-invert);
  animation: pay-modal-in var(--dur-slow) var(--ease-out) both;
}

/* 顶沿 3px 品牌渐变：与侧栏顶沿同一品牌信号，也是"这是浮层"的颜色线索 */
.pay-modal__panel::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  z-index: 1;
  height: 3px;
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

/* ── 尺寸档位：用户可在弹窗内切换（标准 / 宽 / 全屏） ────────────────
 * 为什么用 `width` 覆盖而不是改容器内边距：
 * 表单字段的列数由容器宽度决定（FormDrawer 的 grid 用 auto-fit），
 * 只有真正改变弹窗宽度，字段才会从 1 列变 2 列 —— 这正是用户点"放大"想要的结果。
 * `!important` 不用于此处：靠选择器特异性（两个类连写）压过单类宽度即可。 */
.pay-modal__panel.is-size-wide {
  width: min(90vw, 1600px);
}

/* 全屏：铺满视口，去掉圆角与外边距，让它真的像"全屏"而不是"很大的弹窗" */
.pay-modal__panel.is-size-full {
  width: 100vw;
  max-width: 100vw;
  height: 100vh;
  max-height: 100vh;
  border-radius: 0;
  border: 0;
}

/* 全屏时容器不再留白：留白会让 100vw 的面板被内边距挤窄，出现 1px 缝隙 */
.pay-modal:has(.is-size-full) {
  padding: 0;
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
  padding: var(--space-5) var(--space-6) var(--space-4);
  background: var(--surface-3);
  border-bottom: 1px solid var(--border);
}

.pay-modal__heading {
  min-width: 0;
}

.pay-modal__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: var(--weight-bold);
  font-size: 17px;
  letter-spacing: var(--tracking-tight);
  line-height: 1.4;
}

.pay-modal__subtitle {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.pay-modal__head-actions {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  align-items: center;
}

/* 关闭按钮：hover 才出现底，避免常驻"×"抢视线；
 * 尺寸 32px 是触控下限的一半余量，指针设备够用。 */


/* 尺寸切换按钮：文字 + 图标，比纯图标更容易读懂当前在哪一档。
 * 不用"小/中/大"三档：那需要用户记住哪档是默认；
 * 「标准/宽/全屏」直接说明形态，且"标准"天然是默认值。 */
.pay-modal__size {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  height: 32px;
  padding: 0 10px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label-sm);
  font-weight: var(--weight-medium);
  white-space: nowrap;
  background: transparent;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-modal__size:hover {
  color: var(--ink-1);
  background: var(--surface-2);
  border-color: var(--border-strong);
}

.pay-modal__size:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 1px;
}

.pay-modal__size[aria-pressed='true'] {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

/* 小屏：只留图标，省出宽度给标题（<768 时按钮本就隐藏，
 * 这里覆盖 768–1023 的更紧布局） */
@media (width <= 1023px) {
  .pay-modal__size {
    padding: 0 6px;
  }
}

.pay-modal__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  padding: 0;
  color: var(--ink-3);
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out),
    transform var(--dur-fast) var(--ease-out);
}

.pay-modal__close:hover {
  color: var(--ink-1);
  background: var(--surface-2);
}

.pay-modal__close:active {
  transform: scale(0.92);
}

.pay-modal__close:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 1px;
}

/* ── 第 3 层：正文独立滚动。标头与底栏始终可见，表单再长也不顶走操作区 ── */
.pay-modal__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  padding: var(--space-5) var(--space-6) var(--space-6);
  overflow-y: auto;
  background: var(--surface-3);
  overscroll-behavior: contain;
}

/*
 * 正文里的单根内容节点撑满可用高度。
 *
 * 为什么：全屏后视口 1000px，而表单只有 8 个字段（约 200px）——
 * 内容不撑满时下方会留 60% 的纯色空白（实测约占可视高度 46%），
 * "全屏"就只剩"更大的空白"。让根节点 `flex: 1`，配合表单自身的
 * 自适应列数，字段才能真正铺开。
 */
.pay-modal__body > :deep(*) {
  flex: 0 0 auto;
}

.pay-modal__body > :deep(*:only-child) {
  flex: 1 1 auto;
  min-height: 0;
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
  padding: 0;
  background: transparent;
  border: 0;
  box-shadow: none;
}

.pay-modal__body :deep(.actions) {
  padding-top: var(--space-2);
}

/* 底栏：L2 凹陷面，与正文的 L3 拉开一档，"这是固定区"一眼可辨 */
.pay-modal__foot {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  justify-content: flex-end;
  padding: var(--space-3) var(--space-6);
  padding-bottom: max(var(--space-3), env(safe-area-inset-bottom));
  background: var(--surface-2);
  border-top: 1px solid var(--border);
  box-shadow: var(--shadow-inset);
}

@keyframes pay-modal-fade {
  from {
    opacity: 0;
  }

  to {
    opacity: 1;
  }
}

/* 进场只用 opacity + transform：不动 layout，长表单里也能 60fps */
@keyframes pay-modal-in {
  from {
    opacity: 0;
    transform: translate3d(0, 10px, 0) scale(0.975);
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

  .pay-modal__close:active {
    transform: none;
  }
}

/* 全屏时正文保留可读边距：贴边的长行很难读，全屏不等于信息堆到屏幕边缘 */
.pay-modal__panel.is-size-full .pay-modal__body {
  padding-inline: var(--space-8);
}
</style>
