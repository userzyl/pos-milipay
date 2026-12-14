<script setup lang="ts">
/**
 * 表格页脚（`PayDataTable` 子组件）。
 *
 * 抽出的理由：`PayDataTable` 已逼近 300 行上限，而页脚的"总数 + 翻页"
 * 是唯一可以整体搬走、不留耦合的部分——它只依赖 4 个数字与 1 个回调。
 *
 * 翻页口径（F10 §4.2）：`page` 从 1 开始；`totalPages` 至少为 1，
 * 因此"共 0 条"时显示 `1 / 1` 而不是 `1 / 0`。
 */
withDefaults(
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

const emit = defineEmits<{ change: [page: number] }>()
</script>

<template>
  <div class="footer">
    <span class="footer__total">共 {{ total }} 条</span>
    <div v-if="showPager" class="footer__pager">
      <button
        type="button"
        class="footer__prev"
        :disabled="page <= 1"
        @click="emit('change', page - 1)"
      >
        上一页
      </button>
      <span class="footer__pages">
        {{ page }} / {{ Math.max(1, Math.ceil(total / Math.max(1, pageSize))) }}
      </span>
      <button
        type="button"
        class="footer__next"
        :disabled="page >= Math.max(1, Math.ceil(total / Math.max(1, pageSize)))"
        @click="emit('change', page + 1)"
      >
        下一页
      </button>
    </div>
  </div>
</template>

<style scoped>
.footer {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-top: 1px solid var(--border);
}

.footer__total {
  color: var(--ink-3);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.footer__pager {
  display: flex;
  gap: 8px;
  align-items: center;
}

.footer__prev,
.footer__next {
  height: 26px;
  padding: 0 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.footer__prev:disabled,
.footer__next:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
}

.footer__prev:not(:disabled):hover,
.footer__next:not(:disabled):hover {
  color: var(--accent);
  border-color: var(--accent);
}

.footer__pages {
  color: var(--ink-2);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}
</style>
