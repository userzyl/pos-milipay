<script setup lang="ts">
import { computed } from 'vue'

/**
 * 表格页脚（`PayDataTable` 子组件）。
 *
 * 规格（用户 2026-12-15 明确要求）：
 *   - 列表底部必须有分页，即使只有 1 条也要显示（不能"看着像没分页"）；
 *   - 每页展示 5–10 条，可在页脚切换「5 条/页」「10 条/页」，默认 10 条；
 *   - 页码从 1 开始；`totalPages` 至少为 1，空数据时显示 `1 / 1`。
 */
const props = withDefaults(
  defineProps<{
    total: number
    page: number
    pageSize: number
    showPager: boolean
  }>(),
  {
    showPager: false
  }
)

const emit = defineEmits<{ change: [page: number, pageSize: number] }>()

const PAGE_SIZE_OPTIONS = [5, 10] as const

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.pageSize))))

function onSizeChange(event: Event): void {
  const next = Number((event.target as HTMLSelectElement).value)
  if (Number.isFinite(next) && next > 0 && next !== props.pageSize) {
    // 改每页条数后回到第 1 页，避免停留在越界页码上。
    emit('change', 1, next)
  }
}
</script>

<template>
  <div class="footer">
    <span class="footer__total">共 {{ total }} 条</span>
    <div v-if="showPager" class="footer__pager">
      <label class="footer__size">
        <span class="footer__sr-only">每页条数</span>
        <select class="footer__size-select" :value="pageSize" @change="onSizeChange">
          <option v-for="size in PAGE_SIZE_OPTIONS" :key="size" :value="size">{{ size }} 条/页</option>
        </select>
      </label>
      <button
        type="button"
        class="footer__prev"
        :disabled="page <= 1"
        @click="emit('change', page - 1, pageSize)"
      >
        上一页
      </button>
      <span class="footer__pages">{{ page }} / {{ totalPages }}</span>
      <button
        type="button"
        class="footer__next"
        :disabled="page >= totalPages"
        @click="emit('change', page + 1, pageSize)"
      >
        下一页
      </button>
    </div>
  </div>
</template>

<style scoped>
/* ── 表格页脚：L2 凹陷面，与表头同族 → 表格"上下有夹子"，中间内容更聚焦 ──
 * 总数用 ink-3 + 等宽；页码用 ink-1 + 等宽；翻页按钮只有 hover 才染主色。 */
.footer {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  padding: var(--space-2) var(--space-4);
  background: var(--surface-2);
  border-top: 1px solid var(--border);
}

.footer__total {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  font-variant-numeric: tabular-nums;
}

.footer__pager {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.footer__sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

.footer__size-select {
  height: 28px;
  padding: 0 6px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label-sm);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.footer__prev,
.footer__next {
  display: inline-flex;
  align-items: center;
  height: 28px;
  padding: 0 var(--space-3);
  color: var(--ink-2);
  font-family: inherit;
  font-weight: var(--weight-medium);
  font-size: var(--text-label-sm);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.footer__prev:hover:not(:disabled),
.footer__next:hover:not(:disabled) {
  color: var(--accent);
  border-color: var(--accent);
}

.footer__prev:disabled,
.footer__next:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
  opacity: 0.6;
}

.footer__pages {
  min-width: 44px;
  color: var(--ink-1);
  font-size: var(--text-label-sm);
  font-variant-numeric: tabular-nums;
  text-align: center;
}
</style>
