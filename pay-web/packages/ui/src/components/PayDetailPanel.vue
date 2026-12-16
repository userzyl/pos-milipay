<script setup lang="ts">
import { computed } from 'vue'
import PayModal from './PayDrawer.vue'
import type { PayDetailItem } from '../types'

/**
 * 详情面板 —— **模态弹层形态**。
 *
 * ## 为什么从"内嵌卡片"改成"模态弹窗"
 *
 * 用户截图 #3 的问题：点「详情」以后，详情块出现在表格上方（内嵌 `<section>`），
 * 既不遮罩、也不抢焦点，滚动时还会被表格推走 —— 用户的感受是"点了没反应"。
 * 后台的详情/编辑应当是一个**明确的弹层**：遮罩、居中、Esc 可关、焦点在层内。
 *
 * ## 为什么不改调用方
 *
 * 14 个页面都用这个组件、都传同样的 `title / items / loading / @close`。
 * 如果让每个页面各自套一层 `PayDrawer`，就是 14 次重复的弹层样板
 * （还要各自处理 open 状态、Esc、焦点）。改组件本身，14 处零改动受益。
 *
 * ## 为什么复用 PayDrawer 而不是自己写 modal
 *
 * `PayDrawer`（即 `PayModal`）已经有：遮罩点击关闭、Esc、焦点圈定、
 * body 滚动锁、teleport 逃出 transform 包含块、尺寸切换 ——
 * 自己再写一遍必然漏其中几条，而且会出现"两个弹层行为不一致"。
 */
const props = withDefaults(
  defineProps<{
    title: string
    items: readonly PayDetailItem[]
    loading?: boolean
    /** 是否显示（默认显示：既有调用方都是 v-if 挂载即显示）。 */
    open?: boolean
  }>(),
  {
    loading: false,
    open: true
  }
)

const emit = defineEmits<{ close: [] }>()

/** 详情内容为空时也要有交代，不能是一片空白。 */
const isEmpty = computed(() => !props.loading && props.items.length === 0)
</script>

<template>
  <PayModal :open="open" :title="title" width="lg" @close="emit('close')">
    <p v-if="loading" class="detail-panel__loading">加载中…</p>
    <p v-else-if="isEmpty" class="detail-panel__empty">暂无可展示的详情。</p>
    <dl v-else class="detail-panel__list">
      <div v-for="item in items" :key="item.label" class="detail-panel__item">
        <dt>{{ item.label }}</dt>
        <dd>{{ item.value }}</dd>
      </div>
    </dl>
  </PayModal>
</template>

<style scoped>
/*
 * 双列键值（窄屏自动一列）。
 * 列间距 32 用来分隔两组信息；行间距由内边距承担，
 * 这样行悬浮时的底色是一整条，视觉上是"一行"而不是两个独立方块。
 */
.detail-panel__list {
  display: grid;
  gap: 0 var(--space-8);
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  margin: 0;
}

.detail-panel__item {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: 96px minmax(0, 1fr);
  padding: 9px var(--space-2);
  margin: 0 calc(var(--space-2) * -1);
  border-radius: var(--radius-xs);
  transition: background-color var(--dur-fast) var(--ease-out);
}

.detail-panel__item:hover {
  background: var(--surface-2);
}

/* 标签：ink-3 + 小一号 + 不换行；值：ink-1 + 等宽数字 + 允许断行 */
.detail-panel__item dt {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.detail-panel__item dd {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.detail-panel__loading,
.detail-panel__empty {
  padding: var(--space-5) 0;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  text-align: center;
}
</style>
