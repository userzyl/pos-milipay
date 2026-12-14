<script setup lang="ts">
import { computed } from 'vue'
import { APPROVAL_STATUS_LABEL, type ApprovalStatus } from '@/api/approval-execute'

/**
 * 审批状态标签（需求 §3.11）。
 *
 * 为什么不直接用 `PayStatusTag`：`shared/status.ts` 的 approval 字典把
 * `APPROVED` 映射成「已通过」，而**审批里「已通过」与「已生效」必须能区分**——
 * 审批人看到「已通过」会以为事情做完了，实际被审对象一点没变。
 * 这里统一走 `APPROVAL_STATUS_LABEL`（`APPROVED` → 「已通过·待执行」），
 * 保证界面文案与接口语义同源。
 *
 * 无障碍 A-01-a/b：状态文字写在标签内部，五种状态文案两两不同（灰化可读）。
 */
const props = defineProps<{ status: ApprovalStatus }>()

const TONE: Readonly<Record<ApprovalStatus, string>> = {
  PENDING: 'warning',
  APPROVED: 'processing',
  EXECUTE_FAILED: 'error',
  EXECUTED: 'success',
  REJECTED: 'default'
}

const label = computed(() => APPROVAL_STATUS_LABEL[props.status] ?? props.status)
const tone = computed(() => TONE[props.status] ?? 'default')
</script>

<template>
  <span class="approval-tag" :class="`is-${tone}`" :data-tone="tone" :data-status="status">
    {{ label }}
  </span>
</template>

<style scoped>
.approval-tag {
  display: inline-block;
  padding: 0 var(--space-2);
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label);
  line-height: 22px;
  white-space: nowrap;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.approval-tag.is-success {
  color: var(--up);
  background: var(--up-soft);
}

.approval-tag.is-processing {
  color: var(--info);
  background: var(--info-soft);
}

.approval-tag.is-warning {
  color: var(--warn);
  background: var(--warn-soft);
}

.approval-tag.is-error {
  color: var(--down);
  background: var(--down-soft);
}

.approval-tag.is-default {
  color: var(--ink-3);
  background: var(--panel-2);
}
</style>
