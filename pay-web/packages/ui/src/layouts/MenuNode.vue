<script setup lang="ts">
import { computed } from 'vue'
import type { Component } from 'vue'
import type { VisibleMenuItem } from '@pos-web/access'
import { RightOutlined } from '@ant-design/icons-vue'

/**
 * 递归菜单节点（1/2/3 级）。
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
    expandedKeys?: readonly string[]
  }>(),
  { depth: 2, iconMode: false, icon: null, activePath: '', expandedKeys: () => [] }
)

const emit = defineEmits<{
  (event: 'navigate', path: string): void
  (event: 'toggle', key: string): void
  /** 图标态下点击分组：请求上层展开侧栏（图标态无法展开子菜单）。 */
  (event: 'expand', key: string): void
}>()

const hasChildren = computed(() => (props.item.children?.length ?? 0) > 0)
const isOpen = computed(() => props.expandedKeys.includes(props.item.key))
const isActive = computed(
  () =>
    Boolean(props.item.path && props.item.path === props.activePath) ||
    (props.item.children ?? []).some((child) => subtreeActive(child, props.activePath))
)

function subtreeActive(node: VisibleMenuItem, activePath: string): boolean {
  if (node.path === activePath) return true
  return (node.children ?? []).some((child) => subtreeActive(child, activePath))
}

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
      <RightOutlined class="menu-node__caret" :class="{ 'is-open': isOpen }" aria-hidden="true" />
    </button>

    <a
      v-else
      class="pay-console__link"
      :class="{ 'is-active': isActive, 'is-disabled': item.disabled }"
      :href="item.path ?? '#'"
      :aria-current="isActive ? 'page' : undefined"
      :aria-disabled="item.disabled ? 'true' : undefined"
      :tabindex="item.disabled ? -1 : undefined"
      :title="item.statusText ? `${item.label}（${item.statusText}）` : item.label"
      @click="onLeafClick"
    >
      <span v-if="depth >= 3 && !iconMode" class="menu-node__dot" aria-hidden="true" />
      <span v-if="icon" class="pay-console__icon" aria-hidden="true">
        <component :is="icon" />
      </span>
      <span v-else-if="iconMode" class="menu-node__glyph" aria-hidden="true">
        {{ glyph(item.label) }}
      </span>
      <span class="pay-console__link-label">
        {{ item.label }}
        <em v-if="item.statusText">（{{ item.statusText }}）</em>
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

.menu-node__group {
  display: flex;
  gap: 10px;
  align-items: center;
  width: 100%;
  height: 38px;
  padding: 0 var(--space-3);
  margin-bottom: 2px;
  color: var(--nav-ink);
  font-family: inherit;
  font-size: var(--text-label);
  font-weight: 500;
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: var(--radius-md);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.menu-node__group:hover {
  color: var(--nav-ink-1);
  background: var(--nav-2);
}

.menu-node__group.is-active {
  color: var(--nav-ink-1);
}

.menu-node__group.is-disabled {
  color: var(--nav-ink-3);
  cursor: not-allowed;
}

/* ── 叶子入口 ────────────────────────────────────────────
 * 与 ConsoleLayout 的「首页」入口同源（同一套视觉值）。两处分开是因为
 * Vue scoped CSS 不会作用到子组件内部；改一处必须同步改另一处。 */
.pay-console__link {
  position: relative;
  display: flex;
  gap: 10px;
  align-items: center;
  height: 38px;
  padding: 0 var(--space-3);
  margin-bottom: 2px;
  overflow: hidden;
  color: var(--nav-ink);
  font-size: var(--text-label);
  text-decoration: none;
  border-radius: var(--radius-md);
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__link:hover {
  color: var(--nav-ink-1);
  background: var(--nav-2);
}

.pay-console__link.is-active {
  color: var(--nav-accent);
  font-weight: 600;
  background: var(--nav-active-bg);
}

.pay-console__link.is-active::before {
  position: absolute;
  top: 9px;
  bottom: 9px;
  left: 0;
  width: 3px;
  content: '';
  background: var(--nav-accent);
  border-radius: var(--radius-pill);
}

.pay-console__link.is-disabled {
  color: var(--nav-ink-3);
  cursor: not-allowed;
  opacity: 0.72;
}

.pay-console__link.is-disabled:hover {
  background: transparent;
}

.pay-console__icon {
  display: inline-flex;
  flex: 0 0 18px;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  font-size: 16px;
  opacity: 0.86;
}

.pay-console__icon :deep(svg) {
  width: 16px;
  height: 16px;
}

.pay-console__link-label {
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-console__link-label em {
  color: var(--nav-ink-3);
  font-style: normal;
  font-size: var(--text-caption);
}

.menu-node__glyph {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--nav-ink-1);
  font-weight: 650;
  font-size: 11px;
  background: var(--nav-2);
  border-radius: 7px;
}

/* ── 图标态：只留图标/首字标，菜单不可展开 ───────────────────
 * 注意：Vue scoped CSS 的 `:global(A) B` 会把 B 丢掉，必须把整条选择器
 * 写进 `:global(...)` 里，否则会错误放大到 `.pay-console.is-icon` 根节点。 */
:global(.pay-console.is-icon .menu-node__group) {
  justify-content: center;
  height: 40px;
  padding: 0;
}

:global(.pay-console.is-icon .menu-node__label),
:global(.pay-console.is-icon .menu-node__caret),
:global(.pay-console.is-icon .menu-node__dot) {
  display: none;
}

:global(.pay-console.is-icon .pay-console__link) {
  justify-content: center;
  height: 40px;
  padding: 0;
}

:global(.pay-console.is-icon .pay-console__link-label) {
  display: none;
}

:global(.pay-console.is-icon .menu-node__children) {
  display: none;
}

.menu-node__icon {
  display: inline-flex;
  flex: 0 0 16px;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  font-size: 15px;
  opacity: 0.8;
}

.menu-node__icon :deep(svg) {
  width: 15px;
  height: 15px;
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
  font-size: var(--text-caption);
}

.menu-node__caret {
  color: var(--nav-ink-3);
  font-size: 10px;
  transition: transform var(--dur-fast) var(--ease-out);
}

.menu-node__caret.is-open {
  transform: rotate(90deg);
}

/* 三级叶子：左侧圆点 + 缩进，避免与二级同形 */
.menu-node__dot {
  flex: 0 0 4px;
  width: 4px;
  height: 4px;
  background: var(--nav-ink-3);
  border-radius: 50%;
  opacity: 0.7;
}

/* 三级叶子：缩进 + 更小字阶，与二级拉开层级 */
.menu-node--d3 :deep(.pay-console__link) {
  height: 34px;
  padding-left: var(--space-3);
  margin-left: var(--space-4);
  font-size: var(--text-label-sm);
}

.menu-node__children {
  padding: 0;
  margin: 0 0 4px 21px;
  list-style: none;
  border-left: 1px solid var(--nav-border);
}
</style>
