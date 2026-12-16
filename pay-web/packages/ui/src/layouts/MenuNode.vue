<script setup lang="ts">
import { computed } from 'vue'
import type { Component } from 'vue'
import type { VisibleMenuItem } from '@pos-web/access'
import { RightOutlined } from '@ant-design/icons-vue'

/**
 * 递归菜单节点（二级 / 三级）。
 *
 * 视觉语法（V7 视觉规范 §8、诊断 §1.2）——三级必须能"一眼看出层级"：
 *   二级（分组）：34px 高，可展开，右侧折叠箭头，字重 500
 *   三级（叶子）：34px 高，21px 缩进 + 左侧 1px 引导线 + 4px 圆点，
 *                激活时叠加左 2px 主色条 + 软底
 * 旧实现三级只差 12px 缩进、字号相同，展开后是一长串同权重文字，
 * 这是用户说"层级看不出来"的直接原因。
 *
 * - 有 children：可展开分组，点击切换展开（不跳转）；
 * - 无 children：叶子入口，渲染为 `<a>`，点击交给上层导航（SPA push）；
 * - ready=false：保留入口但禁用并提示"即将开放"。
 *
 * 交互约定：叶子用 `<a href>` 而不是 `<button>`——可被键盘 Tab、可复制链接、
 * 新标签页打开也符合预期；真正的路由跳转仍由 ConsoleLayout 统一发 `navigate`。
 */
const props = withDefaults(
  defineProps<{
    item: VisibleMenuItem
    depth?: number
    iconMode?: boolean
    icon?: Component | null
    activePath?: string
    /** 命中的菜单 key 集合（由布局壳按 path + query 算出，避免父/子同时高亮）。 */
    activeKeys?: readonly string[]
    expandedKeys?: readonly string[]
  }>(),
  {
    depth: 2,
    iconMode: false,
    icon: null,
    activePath: '',
    activeKeys: () => [],
    expandedKeys: () => []
  }
)

const emit = defineEmits<{
  (event: 'navigate', path: string): void
  (event: 'toggle', key: string): void
  /** 图标态下点击分组：请求上层展开侧栏（图标态无法展开子菜单）。 */
  (event: 'expand', key: string): void
}>()

const hasChildren = computed(() => (props.item.children?.length ?? 0) > 0)
const isOpen = computed(() => props.expandedKeys.includes(props.item.key))
/** 自身命中，或任一后代命中（分组需要"含命中项"的弱高亮）。 */
const isActive = computed(() => props.activeKeys.includes(props.item.key))

function glyph(label: string): string {
  return label.trim().slice(0, 1).toUpperCase() || '·'
}

function onLeafClick(event: MouseEvent): void {
  if (props.item.disabled) {
    event.preventDefault()
    return
  }
  if (!props.item.path) return
  event.preventDefault()
  emit('navigate', props.item.path)
}

function toggle(): void {
  if (props.item.disabled) return
  // 图标态没有展开空间：先请求上层展开侧栏，再打开该分组。
  if (props.iconMode && hasChildren.value) {
    emit('expand', props.item.key)
    return
  }
  emit('toggle', props.item.key)
}
</script>

<template>
  <li class="menu-node" :class="[`menu-node--d${depth}`, { 'is-open': isOpen }]">
    <button
      v-if="hasChildren"
      type="button"
      class="menu-node__group"
      :class="{ 'is-active': isActive, 'is-disabled': item.disabled }"
      :title="item.statusText ? `${item.label}（${item.statusText}）` : item.label"
      :aria-expanded="isOpen"
      :disabled="item.disabled"
      @click="toggle"
    >
      <span v-if="icon" class="menu-node__icon" aria-hidden="true">
        <component :is="icon" />
      </span>
      <span v-else-if="iconMode" class="menu-node__glyph" aria-hidden="true">
        {{ glyph(item.label) }}
      </span>
      <span class="menu-node__label">
        {{ item.label }}
        <em v-if="item.statusText">（{{ item.statusText }}）</em>
      </span>
      <!--
        待处置红点：数字来自工作台待办聚合（运行时注入，非静态菜单配置）。
        0 与 undefined 都不渲染 —— 一个"0"的红点只会让人白跑一趟。
      -->
      <span v-if="item.badge && item.badge > 0" class="menu-node__badge" :title="`待处置 ${item.badge} 项`">
        {{ item.badge > 99 ? '99+' : item.badge }}
      </span>
      <RightOutlined class="menu-node__caret" :class="{ 'is-open': isOpen }" aria-hidden="true" />
    </button>

    <a
      v-else
      class="menu-node__leaf"
      :class="{ 'is-active': isActive, 'is-disabled': item.disabled }"
      :href="item.path ?? '#'"
      :aria-current="isActive ? 'page' : undefined"
      :aria-disabled="item.disabled ? 'true' : undefined"
      :tabindex="item.disabled ? -1 : undefined"
      :title="item.statusText ? `${item.label}（${item.statusText}）` : item.label"
      @click="onLeafClick"
    >
      <span v-if="depth >= 3" class="menu-node__dot" aria-hidden="true" />
      <span v-if="icon && depth < 3" class="menu-node__icon" aria-hidden="true">
        <component :is="icon" />
      </span>
      <span v-else-if="iconMode && depth < 3" class="menu-node__glyph" aria-hidden="true">
        {{ glyph(item.label) }}
      </span>
      <span class="menu-node__label">
        {{ item.label }}
        <em v-if="item.statusText">（{{ item.statusText }}）</em>
      </span>
      <!--
        待处置红点：数字来自工作台待办聚合（运行时注入，非静态菜单配置）。
        0 与 undefined 都不渲染 —— 一个"0"的红点只会让人白跑一趟。
      -->
      <span v-if="item.badge && item.badge > 0" class="menu-node__badge" :title="`待处置 ${item.badge} 项`">
        {{ item.badge > 99 ? '99+' : item.badge }}
      </span>
    </a>

    <ul v-if="hasChildren && isOpen" class="menu-node__children">
      <MenuNode
        v-for="child in item.children"
        :key="child.key"
        :item="child"
        :depth="depth + 1"
        :icon-mode="iconMode"
        :active-path="activePath"
        :active-keys="activeKeys"
        :expanded-keys="expandedKeys"
        @navigate="emit('navigate', $event)"
        @toggle="emit('toggle', $event)"
        @expand="emit('expand', $event)"
      />
    </ul>
  </li>
</template>

<style scoped>
.menu-node {
  list-style: none;
}

/* ── 二级：34px，可展开分组 ─────────────────────────────────── */
.menu-node__group {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 100%;
  height: 34px;
  padding: 0 var(--space-2) 0 10px;
  margin-bottom: 1px;
  color: var(--nav-ink);
  font-family: inherit;
  font-size: var(--text-label);
  font-weight: var(--weight-medium);
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.menu-node__group:hover {
  color: var(--nav-ink-1);
  background: var(--nav-2);
}

/* 含命中后代：只提字色与字重，不给底色（否则整条链都像被选中） */
.menu-node__group.is-active {
  color: var(--nav-ink-1);
  font-weight: var(--weight-semibold);
}

.menu-node__group.is-disabled {
  color: var(--nav-ink-3);
  cursor: not-allowed;
}

/* ── 叶子：二级 34px / 三级 34px + 21px 缩进 + 圆点 ───────────── */
.menu-node__leaf {
  position: relative;
  display: flex;
  gap: 8px;
  align-items: center;
  height: 34px;
  padding: 0 var(--space-2) 0 10px;
  margin-bottom: 1px;
  overflow: hidden;
  color: var(--nav-ink);
  font-size: var(--text-label);
  text-decoration: none;
  border-radius: var(--radius-sm);
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.menu-node__leaf:hover {
  color: var(--nav-ink-1);
  background: var(--nav-2);
}

.menu-node__leaf.is-active {
  color: var(--nav-accent);
  font-weight: var(--weight-semibold);
  background: var(--nav-active-bg);
}

/* 激活左 2px 条：第二通道（不靠颜色也能定位当前页） */
.menu-node__leaf.is-active::before {
  position: absolute;
  top: 7px;
  bottom: 7px;
  left: 0;
  width: 2px;
  content: '';
  background: var(--nav-accent);
  border-radius: var(--radius-pill);
}

.menu-node__leaf.is-disabled {
  color: var(--nav-ink-3);
  cursor: not-allowed;
  opacity: 0.72;
}

.menu-node__leaf.is-disabled:hover {
  background: transparent;
}

.menu-node__icon {
  display: inline-flex;
  flex: 0 0 16px;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  font-size: 14px;
  opacity: 0.8;
}

.menu-node__icon :deep(svg) {
  width: 14px;
  height: 14px;
}

.menu-node__badge {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  margin-left: auto;
  color: var(--on-accent);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  line-height: 18px;
  text-align: center;
  background: var(--danger, #d93025);
  border-radius: 9px;
}

.menu-node__label {
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.menu-node__label em {
  color: var(--nav-ink-3);
  font-style: normal;
  font-size: var(--text-micro);
}

.menu-node__caret {
  color: var(--nav-ink-3);
  font-size: 9px;
  transition: transform var(--dur-fast) var(--ease-out);
}

.menu-node__caret.is-open {
  transform: rotate(90deg);
}

.menu-node__glyph {
  display: inline-flex;
  flex: 0 0 22px;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--nav-ink-1);
  font-weight: var(--weight-bold);
  font-size: 11px;
  background: var(--nav-2);
  border-radius: 7px;
}

/* ── 三级：缩进 21px + 左侧 1px 引导线 + 4px 圆点 ──────────────
 * 引导线画在 <ul> 的左边框上，圆点绝对定位压在线上，
 * 让"这条线从这个分组一直延伸下来"，层级关系一眼可辨。
 * 线用 --nav-3（比 --nav-border 深一档）：9% 白在深色底上几乎看不见，
 * 而这条线是三级语法的唯一"承载物"，必须可辨。 */
.menu-node__children {
  padding: 0;
  margin: 0 0 4px 15px;
  list-style: none;
  border-left: 1px solid var(--nav-3);
}

.menu-node--d3 .menu-node__leaf {
  padding-left: 14px;
  font-size: var(--text-label-sm);
}

.menu-node__dot {
  flex: 0 0 4px;
  width: 4px;
  height: 4px;
  margin-left: -2px;
  background: var(--nav-ink-3);
  border-radius: 50%;
  opacity: 0.8;
}

.menu-node--d3 .menu-node__leaf.is-active .menu-node__dot {
  background: var(--nav-accent);
  opacity: 1;
  box-shadow: 0 0 0 3px var(--nav-active-bg);
}

/* ── 图标态：只留图标/首字标 ────────────────────────────────
 * 注意：Vue scoped CSS 的 `:global(A) B` 会把 B 丢掉，必须把整条选择器
 * 写进 `:global(...)` 里，否则会错误放大到 `.pay-console.is-icon` 根节点。 */
:global(.pay-console.is-icon .menu-node__group) {
  justify-content: center;
  height: 36px;
  padding: 0;
}

:global(.pay-console.is-icon .menu-node__label),
:global(.pay-console.is-icon .menu-node__caret),
:global(.pay-console.is-icon .menu-node__dot) {
  display: none;
}

:global(.pay-console.is-icon .menu-node__leaf) {
  justify-content: center;
  height: 36px;
  padding: 0;
}

:global(.pay-console.is-icon .menu-node__children) {
  display: none;
}

@media (prefers-reduced-motion: reduce) {
  .menu-node__group,
  .menu-node__leaf,
  .menu-node__caret {
    transition: none;
  }
}
</style>
