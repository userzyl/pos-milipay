<script setup lang="ts">
import { canExecute, executeHint, type ApprovalRecord } from '@/api/approval-execute'

/**
 * 审批行内操作区（需求 §3.11）。
 *
 * 只看得见「通过 / 驳回」两张可点的牌：**没有执行按钮**。
 * 后端实测没有 `/approvals/execute`，放一个必然 404 的按钮只会让操作者
 * 反复重试；而"通过后对象未变"这件事必须用文字讲清楚。
 *
 * 权限只做减法（H4）：无审批权限时整块不渲染，不出现置灰按钮。
 * `canExecuteApproval` 仅保留上层传参兼容，不控制任何按钮。
 */
const props = defineProps<{
  record: ApprovalRecord
  canDecide: boolean
  /** 兼容上层传参；后端无执行接口，入口恒不渲染。 */
  canExecuteApproval?: boolean
  readonly: boolean
}>()

const emit = defineEmits<{ decide: [decision: 'APPROVE' | 'REJECT'] }>()

function shouldShowDecide(): boolean {
  return props.canDecide && !props.readonly && props.record.status === 'PENDING'
}

/** 待执行状态必须给出说明，否则查看者会以为审批没通过或系统坏了。 */
function showPendingHint(): boolean {
  return canExecute(props.record)
}
</script>

<template>
  <div class="ops">
    <template v-if="shouldShowDecide()">
      <button type="button" class="link-button" @click="emit('decide', 'APPROVE')">通过</button>
      <button type="button" class="link-button is-danger" @click="emit('decide', 'REJECT')">
        驳回
      </button>
    </template>

    <span v-if="showPendingHint()" class="ops__hint">{{ executeHint(record) }}</span>
  </div>
</template>

<style scoped>
.ops {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
  align-items: baseline;
}

.ops__hint {
  flex: 1 1 100%;
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.5;
}

.link-button {
  padding: 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: none;
  border: 0;
  cursor: pointer;
}

.link-button.is-danger {
  color: var(--down);
}
</style>
