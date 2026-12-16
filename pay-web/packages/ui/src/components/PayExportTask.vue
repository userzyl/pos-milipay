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
/* ── 导出任务清单：每条 = L1 微卡 + 两行（主行信息 / 元信息）+ 右侧下载 ──
 * 卡与卡之间用 8px 间距而不是描边叠加，避免"列表里套列表"的边框堆叠。
 * 状态胶囊与 PayStatusTag 同构（软底无描边），挪动时不会觉得是另一套语言。 */
.pay-export__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-export__item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 6px var(--space-3);
  padding: var(--space-3) var(--space-4);
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out);
}

.pay-export__item:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-1);
}

.pay-export__main {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  min-width: 0;
}

/* 任务号：等宽 + 600 字重，是这一行的主语 */
.pay-export__no {
  overflow: hidden;
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-body-sm);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-export__type {
  flex: 0 0 auto;
  color: var(--ink-4);
  font-size: var(--text-micro);
}

.pay-export__status {
  flex: 0 0 auto;
  padding: 0 7px;
  color: var(--ink-3);
  font-size: var(--text-micro);
  font-weight: var(--weight-semibold);
  line-height: 18px;
  white-space: nowrap;
  background: var(--surface-2);
  border-radius: var(--radius-pill);
}

.pay-export__status.is-running,
.pay-export__status.is-pending {
  color: var(--warn);
  background: var(--warn-soft);
}

.pay-export__status.is-done {
  color: var(--up);
  background: var(--up-soft);
}

.pay-export__status.is-failed {
  color: var(--down);
  background: var(--down-soft);
}

.pay-export__meta {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  color: var(--ink-3);
  font-size: var(--text-micro);
  font-variant-numeric: tabular-nums;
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
  color: var(--ink-4);
  font-size: var(--text-label);
}
</style>
