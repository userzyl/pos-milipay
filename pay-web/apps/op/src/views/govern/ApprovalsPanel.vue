<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { formatDateTime, displayValue } from '@pos-web/shared'
import {DictText, PayDataTable, PayQueryForm, PayStatusTag   } from '@pos-web/ui'
import type { ApprovalRecord, ApprovalStatus } from '@/api/approval-execute'
import ApprovalRowOps from './approvals/ApprovalRowOps.vue'
import ApprovalStatusPill from './approvals/ApprovalStatusPill.vue'
import {
  APPROVAL_COLUMNS,
  APPROVAL_EMPTY_TEXT,
  APPROVAL_STATUS_OPTIONS
} from './approvals/approval-columns'
import { useApprovalActions } from './approvals/use-approval-actions'
import { useListFilter } from '@/composables/useListFilter'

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

/**
 * 关键字筛选（前端筛）。
 *
 * 状态筛选由服务端做（接口只接受 status 参数）；关键字在页面内做 ——
 * 审批单按 `approval_no` / 被审对象 / 申请人找。
 */
const { state: filters, visible: visibleRows, clear: clearFilters } = useListFilter(
  computed(() => actions.rows.value),
  { searchable: (row) => [row.approval_no, row.target_no, row.target_name, row.applicant] }
)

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

    <PayQueryForm
      :loading="actions.loading.value"
      @search="actions.load"
      @reset="() => { actions.status.value = ''; clearFilters() }"
    >
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="审批单号 / 被审对象 / 申请人"
          aria-label="按审批单号、被审对象或申请人搜索"
        />
      </label>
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

    <p class="panel__legend">
      状态含义：<strong>已通过·待执行</strong> 表示审批人已同意但对象<strong>尚未变更</strong>；
      <strong>已执行</strong> 才是真正生效。两者不可合并——合并会让审批人误以为事情已经做完。
      本页只做审批，不提供执行入口：<strong>执行由下游业务系统完成</strong>，后端亦无执行接口。
    </p>

    <PayDataTable
      :searchable="false"
      :columns="APPROVAL_COLUMNS"
      :rows="visibleRows"
      row-key="approval_no"
      :state="actions.listError.value ? 'error' : 'ready'"
      :loading="actions.loading.value"
      :error-text="actions.listError.value"
      :empty-scene="actions.status.value ? 'filtered' : 'firstUse'"
      :empty-text="APPROVAL_EMPTY_TEXT"
      :total="visibleRows.length"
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
                <PayStatusTag
          v-else-if="column.key === 'channel_status'"
          dict="channelStatus"
          :code="String(record['channel_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'source_status'"
          dict="sourceStatus"
          :code="String(record['source_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'diff_status'"
          dict="reconDiffStatus"
          :code="String(record['diff_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'approval_status'"
          dict="approvalStatus"
          :code="String(record['approval_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'job_status'"
          dict="jobRunStatus"
          :code="String(record['job_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'run_status'"
          dict="jobRunStatus"
          :code="String(record['run_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'tenant_status'"
          dict="tenantStage"
          :code="String(record['tenant_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'state'"
          dict="enableStatus"
          :code="String(record['state'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'pay_status'"
          kind="payment"
          :code="String(record['pay_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'payment_status'"
          kind="payment"
          :code="String(record['payment_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'refund_status'"
          kind="refund"
          :code="String(record['refund_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'settle_status'"
          kind="settlement"
          :code="String(record['settle_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'settlement_status'"
          kind="settlement"
          :code="String(record['settlement_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'payout_status'"
          kind="payout"
          :code="String(record['payout_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'split_status'"
          kind="split"
          :code="String(record['split_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'invoice_status'"
          kind="invoice"
          :code="String(record['invoice_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'deposit_status'"
          kind="deposit"
          :code="String(record['deposit_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'applyment_status'"
          kind="applyment"
          :code="String(record['applyment_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'account_status'"
          kind="account"
          :code="String(record['account_status'] ?? '')"
        />
                <DictText
          v-else-if="column.key === 'channel_type'"
          kind="channelType"
          :code="record['channel_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'access_mode'"
          kind="accessMode"
          :code="record['access_mode'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'settle_mode'"
          kind="settleMode"
          :code="record['settle_mode'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'scene_code'"
          kind="sceneCode"
          :code="record['scene_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'capability_code'"
          kind="sceneCode"
          :code="record['capability_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'category_code'"
          kind="merchantCategory"
          :code="record['category_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'parent_code'"
          kind="parentCategory"
          :code="record['parent_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'platform_status'"
          kind="statusMapResult"
          :code="record['platform_status'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'entry_mode'"
          kind="entryMode"
          :code="record['entry_mode'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'risk_level'"
          kind="riskLevel"
          :code="record['risk_level'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'merchant_type'"
          kind="orgType"
          :code="record['merchant_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'pool_type'"
          kind="abnormalPoolType"
          :code="record['pool_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'decision'"
          kind="routeDecision"
          :code="record['decision'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'diff_type'"
          kind="reconDiffType"
          :code="record['diff_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'account_type'"
          kind="accountType"
          :code="record['account_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'tier'"
          kind="planTier"
          :code="record['tier'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'tenant_type'"
          kind="tenantType"
          :code="record['tenant_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'plan_no'"
          kind="saasPlan"
          :code="record['plan_no'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'webhook_status'"
          kind="appHealth"
          :code="record['webhook_status'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'app_status'"
          kind="enableStatus"
          :code="record['app_status'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'role_code'"
          kind="roleCode"
          :code="record['role_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'job_code'"
          kind="jobCode"
          :code="record['job_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'exclusive_duty'"
          kind="exclusiveDuty"
          :code="record['exclusive_duty'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'report_type'"
          kind="reportType"
          :code="record['report_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'target_type'"
          kind="approvalBiz"
          :code="record['target_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'approval_type'"
          kind="approvalType"
          :code="record['approval_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'hold_target'"
          kind="orgType"
          :code="record['hold_target'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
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
