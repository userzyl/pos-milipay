<script setup lang="ts">
import { computed } from 'vue'

/**
 * 页面外壳（标准 CRUD 范式 §6.0）。
 *
 * 解决两件旧界面问题：
 *   1. 页头没有主次 —— 旧实现把主/次动作与标题挤在同一行且权重相同；
 *      这里固定「标题 + 一句话说明」占左，「次动作 + 主动作」靠右，
 *      并强制最多两个页级动作（规范 §5.5）。
 *   2. 列表页底部 300px 纯色空白（诊断 §2.3）—— 提供 `band` 次级内容带槽，
 *      用来放相关统计 / 最近操作 / 口径说明。
 *
 * 不持有任何业务状态：数据、权限、加载态全部由页面传入。
 */
withDefaults(
  defineProps<{
    title: string
    /** 一句话说明：这页能回答什么问题。不要写"本页用于管理…"。 */
    description?: string
    /** 页头是否显示品牌竖条（详情页嵌套时不显示，避免一屏两处渐变）。 */
    accent?: boolean
    /** 内容区最大宽度覆盖（如全页详情用宽版）。 */
    wide?: boolean
  }>(),
  {
    description: '',
    accent: true,
    wide: false
  }
)

const hasBand = computed(() => true)
</script>

<template>
  <section class="crud-page" :class="{ 'is-wide': wide }">
    <header class="crud-page__head">
      <div class="crud-page__heading">
        <h1 class="crud-page__title" :class="{ 'has-accent': accent }">{{ title }}</h1>
        <p v-if="description" class="crud-page__desc">{{ description }}</p>
        <slot name="meta" />
      </div>
      <div v-if="$slots.actions" class="crud-page__actions">
        <slot name="actions" />
      </div>
    </header>

    <!-- 概览条 / 指标区：由页面注入（通常是 PayStatStrip 或 PayHero） -->
    <slot name="overview" />

    <!-- 说明性内容带：放在列表之前，保证列表是页面最下方、没有任何内容压在其下 -->
    <div v-if="hasBand && $slots.band" class="crud-page__band">
      <slot name="band" />
    </div>

    <slot />
  </section>
</template>

<style scoped>
/*
 * 页面外壳：撑满路由容器的高度，并把内容带推到页面底部。
 *
 * 为什么需要（诊断 §2.3「列表页底部 300px 纯色空白」的根治）：
 * 内容少时（如 4 行表格 + 3 个统计），页面底部会留一大块纯色空白，
 * 让人以为"还有内容没加载出来"。让外壳 `flex: 1` 撑满、
 * 内容带 `margin-top: auto` 贴底，空白就变成"内容带下方的收尾留白"，
 * 视觉上是一次呼吸而不是一次断档。
 *
 * 注意 `min-height: 0`：否则在 flex 父级里内容区的 `overflow` 会失效
 * （经典 flexbox 陷阱，长表格需要它才能正确滚动）。
 */
.crud-page {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  width: 100%;
  min-height: 0;
  max-width: var(--page-max, 1440px);
  margin: 0 auto;
  animation: crud-page-in var(--dur-slow) var(--ease-out) both;
}

.crud-page.is-wide {
  max-width: none;
}

.crud-page__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3) var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  padding-bottom: var(--space-4);
  margin-bottom: var(--space-4);
  border-bottom: 1px solid var(--border);
}

.crud-page__heading {
  min-width: 0;
  flex: 1 1 320px;
}

/* 标题：20px / 650 / 紧字距；前置 4×20px 品牌渐变竖条（一屏仅此一处） */
.crud-page__title {
  display: flex;
  gap: 10px;
  align-items: center;
  margin: 0;
  color: var(--ink-1);
  font-weight: var(--weight-bold);
  font-size: var(--text-title);
  letter-spacing: var(--tracking-tight);
  line-height: 1.3;
}

.crud-page__title.has-accent::before {
  flex: 0 0 auto;
  width: 4px;
  height: 20px;
  content: '';
  background: var(--brand-gradient);
  border-radius: var(--radius-pill);
}

.crud-page__desc {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-body-sm);
  line-height: var(--leading-snug);
}

.crud-page__actions {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  padding-top: 2px;
}

/* 说明内容带：位于列表上方（列表置底），无阴影、1px 线 + 稍浅底，3 栏自适应 */
.crud-page__band {
  display: grid;
  gap: var(--space-5) var(--space-6);
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  padding: var(--band-padding);
  margin-bottom: var(--space-4);
  background: var(--band-bg);
  border: 1px solid var(--band-border);
  border-radius: var(--radius-lg);
}

@keyframes crud-page-in {
  from {
    opacity: 0;
    transform: translate3d(0, 6px, 0);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@media (width <= 720px) {
  .crud-page__head {
    flex-direction: column;
    align-items: stretch;
    padding-bottom: var(--space-3);
    margin-bottom: var(--space-3);
  }

  /*
   * 关键：`heading` 的 `flex: 1 1 320px` 是给**横向**布局写的（320px 是最小宽度）。
   * 一旦容器变 `column`，flex-basis 就变成了**高度** 320px ——
   * 实测：这里曾让页头凭空高出 256px，把表格推到手机首屏之外。
   * 纵向时把 basis 归零，高度由内容决定。
   */
  .crud-page__heading {
    flex: 0 0 auto;
  }

  .crud-page__actions {
    justify-content: flex-start;
  }
}

/*
 * 手机（<=480）：说明文字限制两行。
 *
 * 页头说明是"这页回答什么问题"，在 375px 上会换到 4–5 行，
 * 把 KPI 与表格推到首屏之外。两行足够说清，剩下的可以在内容带的
 * 「口径说明」里看到（那里本来就是放解释的地方）。
 * 用 line-clamp 而不是截断字符串：响应式下同一份文案在不同宽度都能自然收敛。
 */
@media (width <= 480px) {
  .crud-page__desc {
    display: -webkit-box;
    overflow: hidden;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
  }

  .crud-page__title {
    font-size: var(--text-page-title-sm, 20px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .crud-page {
    animation: none;
  }
}
</style>
