<script setup lang="ts">
import type { PayExportTaskItem } from '../types'

/**
 * 导出任务清单（抽屉内容）。
 *
 * 只渲染任务状态与下载动作；轮询、提交、下载都由页面组合式负责，
 * 组件不持有请求，避免把传输层带进 UI 包。
 */
withDefaults(
  defineProps<{
    tasks: readonly PayExportTaskItem[]
    emptyText?: string
  }>(),
  {
    emptyText: '还没有导出任务'
  }
)

const emit = defineEmits<{ download: [exportNo: string] }>()
</script>

<template>
  <div class="pay-export">
    <ul v-if="tasks.length > 0" class="pay-export__list">
      <li v-for="task in tasks" :key="task.exportNo" class="pay-export__item">
        <div class="pay-export__main">
          <strong class="pay-export__no">{{ task.exportNo }}</strong>
          <span class="pay-export__type">{{ task.exportType }}</span>
          <span class="pay-export__status" :class="`is-${task.status.toLowerCase()}`">
            {{ task.statusLabel }}
          </span>
        </div>
        <div class="pay-export__meta">
          <span class="tabular">{{ task.rowCount === null ? '—' : `${task.rowCount} 行` }}</span>
          <span>{{ task.createdAt }}</span>
          <span v-if="task.note" class="pay-export__note">{{ task.note }}</span>
        </div>
        <button
          type="button"
          class="link-button"
          :disabled="!task.canDownload"
          @click="emit('download', task.exportNo)"
        >
          下载
        </button>
      </li>
    </ul>
    <p v-else class="pay-export__empty">{{ emptyText }}</p>
  </div>
</template>

<style scoped>
.pay-export__list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-export__item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 6px 12px;
  padding: 12px 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.pay-export__main {
  display: flex;
  gap: 10px;
  align-items: center;
  min-width: 0;
}

.pay-export__no {
  overflow: hidden;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-export__type {
  color: var(--ink-3);
  font-size: 11px;
}

.pay-export__status {
  padding: 1px 8px;
  color: var(--info);
  font-size: 11px;
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  border-radius: var(--radius-pill);
}

.pay-export__status.is-running,
.pay-export__status.is-pending {
  color: var(--warn);
  background: var(--warn-soft);
  border-color: var(--warn-border);
}

.pay-export__status.is-done {
  color: var(--up);
  background: var(--up-soft);
  border-color: var(--up-border);
}

.pay-export__status.is-failed {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}

.pay-export__meta {
  display: flex;
  gap: 12px;
  align-items: center;
  color: var(--ink-3);
  font-size: 11px;
}

.pay-export__note {
  color: var(--down);
}

.pay-export__item > .link-button {
  grid-row: 1 / span 2;
  grid-column: 2;
  align-self: center;
}

.pay-export__empty {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
