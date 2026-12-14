<script setup lang="ts">
import { onMounted } from 'vue'
import { formatDateTime } from '@pos-web/shared'
import { PayDataTable, PayQueryForm } from '@pos-web/ui'
import type { ApprovalRecord, ApprovalStatus } from '@/api/approval-execute'
import ApprovalRowOps from './approvals/ApprovalRowOps.vue'
import ApprovalStatusPill from './approvals/ApprovalStatusPill.vue'
import {
  APPROVAL_COLUMNS,
  APPROVAL_EMPTY_TEXT,
  APPROVAL_STATUS_OPTIONS
} from './approvals/approval-columns'
import { useApprovalActions } from './approvals/use-approval-actions'

/**
 * P-OP-11 审批中心：审批「通过 ≠ 执行」两步（需求 §3.11、§15.3，F-12）。
 *
 * `decide(APPROVE)` 只把单据置为 `APPROVED`（界面显示「已通过·待执行」），
 * 被审对象**完全不变**；执行由下游业务系统完成，本页不提供执行入口。
 *
 * 为什么必须两步：审批人判断"该不该做"，执行人判断"现在能不能做"。
 * 合成一步时，一旦目标对象在审批期间失效（费率版本被别人改过、退款单已关闭），
 * 审批记录与实际状态就永久不一致，且没有任何机会拦下来。
 *
 * 三条界面纪律：
 * 1. **`APPROVED` 不得显示为「已通过」**（用 `ApprovalStatusPill`，文案取
 *    `APPROVAL_STATUS_LABEL`），否则审批人会以为事情已经生效；
 * 2. **不渲染执行按钮**：后端实测无 `/approvals/execute`，待执行状态必须给
 *    `executeHint()` 说明"对象未变更 + 由下游执行"，不能让人误读为已完成；
 * 3. 通过意见留档，幂等键在点击那一刻生成，审批调用在 composable 里统一编排。
 */
const props = withDefaults(
  defineProps<{
    canDecide?: boolean
    /** 兼容上层传参：后端无执行接口，有无该权限都不渲染执行入口。 */
    canExecuteApproval?: boolean
    readonly?: boolean
  }>(),
  { canDecide: true, canExecuteApproval: true, readonly: false }
)

/**
 * `onChanged` 用惰性闭包：`useApprovalActions` 返回前拿不到 `actions.load`，
 * 但回调只在写操作完成后才被调用，那时引用已经就绪。
 */
const actions = useApprovalActions(async () => {
  await actions.load()
})

/** `PayDataTable` 的插槽给 `Record<string, unknown>`，收窄回契约类型。 */
function asRecord(value: unknown): ApprovalRecord {
  return value as ApprovalRecord
}

onMounted(() => {
  void actions.load()
})
</script>

<template>
  <section class="panel">
    <header class="panel__head">
      <h2 class="panel__title">审批中心</h2>
      <p class="panel__hint">
        <strong>通过不等于生效</strong>：审批只改单据状态，被审对象在执行前完全不变。
        <span v-if="actions.pendingExecute.value > 0" class="panel__badge">
          有 {{ actions.pendingExecute.value }} 张已通过待执行
        </span>
      </p>
    </header>

    <PayQueryForm :loading="actions.loading.value" @search="actions.load" @reset="actions.status.value = ''">
      <label class="field">
        <span>状态</span>
        <select v-model="actions.status.value">
          <option v-for="item in APPROVAL_STATUS_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actions.actionError.value" class="error" role="alert">
      {{ actions.actionError.value }}
    </p>
    <p v-if="actions.notice.value" class="info" role="status">{{ actions.notice.value }}</p>

    <PayDataTable
      :columns="APPROVAL_COLUMNS"
      :rows="actions.rows.value"
      row-key="approval_no"
      :state="actions.listError.value ? 'error' : 'ready'"
      :loading="actions.loading.value"
      :error-text="actions.listError.value"
      :empty-scene="actions.status.value ? 'filtered' : 'firstUse'"
      :empty-text="APPROVAL_EMPTY_TEXT"
      :total="actions.rows.value.length"
      @retry="actions.load"
    >
      <template #bodyCell="{ column, record }">
        <ApprovalStatusPill
          v-if="column.key === 'status'"
          :status="String(record.status ?? 'PENDING') as ApprovalStatus"
        />
        <span v-else-if="column.key === 'created_at'" class="cell-time">
          {{ formatDateTime(String(record.created_at ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <ApprovalRowOps
          :record="asRecord(record)"
          :can-decide="props.canDecide"
          :can-execute-approval="props.canExecuteApproval"
          :readonly="props.readonly"
          @decide="actions.decide(asRecord(record), $event)"
        />
      </template>
    </PayDataTable>

    <p class="panel__legend">
      状态含义：<strong>已通过·待执行</strong> 表示审批人已同意但对象<strong>尚未变更</strong>；
      <strong>已执行</strong> 才是真正生效。两者不可合并——合并会让审批人误以为事情已经做完。
      本页只做审批，不提供执行入口：<strong>执行由下游业务系统完成</strong>，后端亦无执行接口。
    </p>
  </section>
</template>

<style scoped>
.panel {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--radius-md);
}

.panel__head {
  margin-bottom: var(--space-3);
}

.panel__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.panel__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.panel__hint strong {
  color: var(--ink-2);
}

.panel__badge {
  padding: 1px 8px;
  margin-left: 6px;
  color: var(--warn);
  font-size: 11px;
  background: var(--warn-soft);
  border-radius: var(--radius-pill);
}

.panel__legend {
  margin: var(--space-3) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.panel__legend strong {
  color: var(--ink-2);
}

.error,
.warn,
.info {
  padding: 8px 12px;
  margin: 0 0 12px;
  font-size: var(--text-body);
  line-height: 1.7;
  border: 1px solid;
  border-radius: var(--radius-sm);
}

.error {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}

.warn {
  color: var(--warn);
  background: var(--warn-soft);
  border-color: var(--warn-border);
}

.info {
  color: var(--info);
  background: var(--info-soft);
  border-color: var(--info-border);
}

.cell-time {
  color: var(--ink-2);
  font-variant-numeric: tabular-nums;
}
</style>
