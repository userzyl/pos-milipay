<script setup lang="ts">
import type { PayDetailItem } from '../types'

/**
 * 详情面板（P3-06）。
 *
 * 页面负责取数与格式化；本组件只渲染 key-value 与关闭事件。
 * 视觉：一张卡里两列键值，标签列固定宽度对齐，长值自动换行。
 */
withDefaults(
  defineProps<{
    title: string
    items: readonly PayDetailItem[]
    loading?: boolean
  }>(),
  {
    loading: false
  }
)

const emit = defineEmits<{ close: [] }>()
</script>

<template>
  <section class="pay-detail-panel">
    <header class="pay-detail-panel__header">
      <h2 class="pay-detail-panel__title">{{ title }}</h2>
      <button type="button" class="pay-detail-panel__close" @click="emit('close')">关闭</button>
    </header>
    <p v-if="loading" class="pay-detail-panel__loading">加载中</p>
    <dl v-else class="pay-detail-panel__list">
      <div v-for="item in items" :key="item.label" class="pay-detail-panel__item">
        <dt>{{ item.label }}</dt>
        <dd>{{ item.value }}</dd>
      </div>
    </dl>
  </section>
</template>

<style scoped>
.pay-detail-panel {
  padding: 16px 18px 18px;
  margin-bottom: 16px;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--shadow-1),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.3);
}

.pay-detail-panel__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--border);
}

.pay-detail-panel__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.pay-detail-panel__close {
  padding: 3px 12px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: 12px;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-pill);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.pay-detail-panel__close:hover {
  color: var(--accent);
  border-color: var(--accent);
}

.pay-detail-panel__loading {
  margin: 0;
  color: var(--ink-3);
  font-size: 12px;
}

.pay-detail-panel__list {
  display: grid;
  gap: 0 28px;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  margin: 0;
}

.pay-detail-panel__item {
  display: grid;
  gap: 8px;
  grid-template-columns: 96px minmax(0, 1fr);
  padding: 9px 0;
  border-bottom: 1px solid var(--border);
}

.pay-detail-panel__item dt {
  color: var(--ink-3);
  font-size: 12px;
}

.pay-detail-panel__item dd {
  margin: 0;
  color: var(--ink-1);
  font-size: 13px;
  word-break: break-all;
}
</style>
