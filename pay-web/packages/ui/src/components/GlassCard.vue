<script setup lang="ts">
/**
 * 玻璃卡片（展示组件，不含业务逻辑）。
 *
 * 用途：统一列表页卡片、统计块与表单容器的玻璃皮肤。
 * 视觉令牌全部来自 `@pos-web/ui/styles/global.css` 的 `.glass-card`；
 * 本组件只叠加标题/动作/页脚的结构与内间距档位。
 *
 * 可访问性：默认渲染 `<section>`，标题用 h2；页面已有 h1 时不抢层级。
 */
withDefaults(
  defineProps<{
    title?: string
    subtitle?: string
    /** default：标准玻璃；accent：主色微染（用于一屏唯一的主卡片）。 */
    tone?: 'default' | 'accent'
    /** 内间距档位；none 用于把表格/抽屉直接嵌进卡片。 */
    padding?: 'none' | 'sm' | 'md' | 'lg'
    /** 可点击卡片：hover 时抬升 2px 并加强阴影。 */
    interactive?: boolean
  }>(),
  {
    title: '',
    subtitle: '',
    tone: 'default',
    padding: 'md',
    interactive: false
  }
)
</script>

<template>
  <section
    class="glass-card"
    :class="[
      `is-pad-${padding}`,
      { 'is-accent': tone === 'accent', 'is-interactive': interactive }
    ]"
  >
    <header v-if="title || subtitle || $slots.header || $slots.actions" class="glass-card__head">
      <div class="glass-card__heading">
        <slot name="header">
          <h2 v-if="title" class="glass-card__title">{{ title }}</h2>
          <p v-if="subtitle" class="glass-card__subtitle">{{ subtitle }}</p>
        </slot>
      </div>
      <div v-if="$slots.actions" class="glass-card__actions">
        <slot name="actions" />
      </div>
    </header>
    <div class="glass-card__body">
      <slot />
    </div>
    <footer v-if="$slots.footer" class="glass-card__foot">
      <slot name="footer" />
    </footer>
  </section>
</template>

<style scoped>
/* ── 卡片：V7 一级表面（L1）────────────────────────────────────
 * 视觉权重刻意做得比旧版"轻"：去掉玻璃、去掉内高光边，
 * 只保留 1px 细线 + shadow-1 —— 这样一屏放 6 张卡也不会像 6 个白盒子叠着。
 * 层次由"标题区 L2 底色 + 内容区留白"承担，而不是靠边框加粗。 */
.glass-card {
  transition:
    box-shadow var(--dur-base) var(--ease-out),
    transform var(--dur-base) var(--ease-out),
    border-color var(--dur-base) var(--ease-out);
}

/* 主色微染卡（一屏唯一）：左 3px 主色条 + 极淡光斑，不做整块渐变 */
.glass-card.is-accent {
  background: var(--grad-tile), var(--surface-1);
  border-color: var(--border-strong);
}

.glass-card.is-accent::before {
  position: absolute;
  top: var(--space-4);
  bottom: var(--space-4);
  left: 0;
  width: 3px;
  content: '';
  background: var(--accent);
  border-radius: 0 var(--radius-pill) var(--radius-pill) 0;
}

/* 可点击卡片：hover 抬 2px + shadow-2 + 主色描边，三层反馈同时到位 */
.glass-card.is-interactive {
  cursor: pointer;
}

.glass-card.is-interactive:hover {
  border-color: var(--accent);
  box-shadow:
    var(--shadow-2),
    0 0 0 1px var(--accent-soft-2);
  transform: translateY(-2px);
}

.glass-card.is-interactive:active {
  transform: translateY(0);
  box-shadow: var(--shadow-1);
}

.glass-card.is-interactive:focus-visible {
  outline: none;
  box-shadow:
    var(--shadow-2),
    var(--ring-focus);
}

/* ── 结构 ─────────────────────────────────────────────── */
.glass-card__head {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  border-bottom: 1px solid var(--border);
}

.glass-card__heading {
  min-width: 0;
}

.glass-card__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-section);
  letter-spacing: var(--tracking-tight);
  line-height: 1.45;
}

.glass-card__subtitle {
  margin: 3px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.55;
}

.glass-card__actions {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.glass-card__foot {
  border-top: 1px solid var(--border);
}

/* ── 间距档位：sm 12 / md 16~20 / lg 20~24 ────────────── */
.glass-card.is-pad-none .glass-card__head {
  padding: var(--space-3) var(--space-4);
  margin-bottom: 0;
}

.glass-card.is-pad-none .glass-card__body {
  padding: 0;
}

.glass-card.is-pad-sm .glass-card__head,
.glass-card.is-pad-sm .glass-card__foot {
  padding: var(--space-2) var(--space-3);
}

.glass-card.is-pad-sm .glass-card__body {
  padding: var(--space-3);
}

.glass-card.is-pad-md .glass-card__head,
.glass-card.is-pad-md .glass-card__foot {
  padding: var(--space-3) var(--space-4);
}

.glass-card.is-pad-md .glass-card__body {
  padding: var(--space-4);
}

.glass-card.is-pad-lg .glass-card__head,
.glass-card.is-pad-lg .glass-card__foot {
  padding: var(--space-4) var(--space-5);
}

.glass-card.is-pad-lg .glass-card__body {
  padding: var(--space-5);
}

@media (prefers-reduced-motion: reduce) {
  .glass-card.is-interactive:hover,
  .glass-card.is-interactive:active {
    transform: none;
  }
}
</style>
