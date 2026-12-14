<script setup lang="ts">
import { computed } from 'vue'
import { PayDataTable, PayStatStrip, type PayStatItem, type PayTableColumn } from '@pos-web/ui'
import type { AgentProfitItem, SpProfitView } from '@/api/rate'
import { formatBp } from '@/api/rate-rules'
import { cell } from '../../table-cell'

/**
 * 服务商分润页签（需求 §5.7.1、§5.7.4）。
 *
 * 三条口径必须在这一屏上说清，否则"分润"和"分账"会被混着用（IA §7.2）：
 * 1. 分润**挂公司层**，不挂号源层——同一公司所有号源共用一个值；
 * 2. 服务商应得 = 平台从商户费率里分给它的比例，不是它能全部拿走的；
 * 3. 下级代理从"服务商应得"里再切，因此这里要显示"已分配 / 剩余可分配"。
 */
const props = defineProps<{
  rows: readonly SpProfitView[]
  agents: readonly AgentProfitItem[]
}>()

/** 每行的代理分配量：从 agents 里按 sp_no 聚合，不在模板里做（模板做聚合会重复计算）。 */
const allocatedBySp = computed(() => {
  const map = new Map<string, number>()
  for (const agent of props.agents) {
    if (agent.kind !== 'AGENT') continue
    map.set(agent.sp_no, (map.get(agent.sp_no) ?? 0) + agent.profit_bp)
  }
  return map
})

const tableRows = computed(() =>
  props.rows.map((row) => {
    const allocated = allocatedBySp.value.get(row.sp_no) ?? row.allocated_bp
    return {
      ...row,
      allocated_display: formatBp(allocated),
      remain_display: formatBp(Math.max(0, row.profit_bp - allocated)),
      over: allocated > row.profit_bp
    }
  })
)

const columns: readonly PayTableColumn[] = [
  { key: 'sp_no', title: '服务商编号', dataIndex: 'sp_no', width: 130 },
  { key: 'sp_name', title: '服务商名称', dataIndex: 'sp_name', width: 200 },
  { key: 'profit', title: '服务商应得', dataIndex: 'profit_display', width: 120, align: 'right' },
  { key: 'allocated', title: '已分给下级', dataIndex: 'allocated_display', width: 120, align: 'right' },
  { key: 'remain', title: '剩余可分配', dataIndex: 'remain_display', width: 120, align: 'right' },
  { key: 'contract', title: '合同编号', dataIndex: 'contract_no', width: 140 },
  { key: 'version', title: '版本', dataIndex: 'version_no', width: 150 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const total = props.rows.reduce((sum, row) => sum + row.profit_bp, 0)
  const allocated = tableRows.value.reduce(
    (sum, row) => sum + (allocatedBySp.value.get(row.sp_no) ?? 0),
    0
  )
  const over = tableRows.value.filter((row) => row.over).length
  return [
    {
      label: '服务商应得合计',
      value: formatBp(total),
      hint: '挂公司层，同一公司所有号源共用一个值'
    },
    {
      label: '已分给下级代理',
      value: formatBp(allocated),
      tone: over > 0 ? 'down' : 'neutral',
      hint: over > 0 ? `${over} 家服务商的代理分润已超过应得，须立即修正` : '含二级、三级代理'
    },
    {
      label: '剩余可分配',
      value: formatBp(Math.max(0, total - allocated)),
      tone: 'up',
      hint: '剩余部分归服务商自己，不进平台留存'
    }
  ]
})
</script>

<template>
  <div class="pane">
    <PayStatStrip :items="stats" label="服务商分润概览" />

    <p class="pane__note">
      分润挂<strong>公司层</strong>，不挂号源层；代理分润从"服务商应得"里再切，
      受"逐级递减 + 合计 ≤ 服务商应得"约束，不进入商户费率的恒等式。
    </p>

    <PayDataTable
      :columns="columns"
      :rows="tableRows"
      row-key="sp_no"
      empty-text="还没有服务商分润记录。服务商通过审核并签合同后，平台会按合同生成分润版本。"
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'profit'" class="amount">{{ record.profit_display }}</span>
        <span v-else-if="column.key === 'allocated'" class="amount">
          {{ record.allocated_display }}
          <span v-if="record.over" class="is-bad">超限</span>
        </span>
        <span v-else-if="column.key === 'remain'" class="amount">{{ record.remain_display }}</span>
        <span v-else>{{ cell(record, column) ?? '—' }}</span>
      </template>
    </PayDataTable>
  </div>
</template>

<style scoped>
.pane {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  margin-top: var(--space-4);
}

.pane__note {
  padding: var(--space-3) var(--space-4);
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.pane__note strong {
  color: var(--ink-1);
  font-weight: 600;
}

.amount {
  font-variant-numeric: tabular-nums;
  font-weight: 500;
}

.is-bad {
  margin-left: var(--space-1);
  color: var(--down);
  font-size: var(--text-label-sm);
}
</style>
