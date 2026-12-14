<script setup lang="ts">
import { computed, ref } from 'vue'
import { formatDateTime } from '@pos-web/shared'
import { PayDataTable, type PayTableColumn } from '@pos-web/ui'
import type { RateVersion } from '@/api/rate'
import { rateStatusView } from './rate-status'
import { cell } from '../../table-cell'

/**
 * 费率版本台账（需求 §5.7.2）。
 *
 * 六态一屏可读：草稿 / 审批中 / 待生效 / 生效中 / 已失效 / 已驳回。
 * 这一页存在的意义是"旧版本永不覆盖、永不删除"能被看见——
 * 如果只显示生效中的版本，用户没法相信"历史可追溯"这句话。
 */
const props = defineProps<{
  rows: readonly RateVersion[]
  emptyText: string
}>()

const STATUS_TABS = [
  { key: '', label: '全部' },
  { key: 'DRAFT', label: '草稿' },
  { key: 'APPROVING', label: '审批中' },
  { key: 'PENDING_EFFECT', label: '待生效' },
  { key: 'EFFECTIVE', label: '生效中' },
  { key: 'EXPIRED', label: '已失效' },
  { key: 'REJECTED', label: '已驳回' }
] as const

const status = ref('')

const filtered = computed(() =>
  status.value ? props.rows.filter((row) => row.status === status.value) : props.rows
)

const columns: readonly PayTableColumn[] = [
  { key: 'version_no', title: '版本号', dataIndex: 'version_no', width: 170 },
  { key: 'target', title: '对象', dataIndex: 'target_name', width: 170 },
  { key: 'target_type', title: '类型', dataIndex: 'target_type_label', width: 100 },
  { key: 'dimension', title: '维度', dataIndex: 'dimension_value', width: 140 },
  { key: 'rate', title: '费率', dataIndex: 'rate_display', width: 100, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'basis', title: '依据单号', dataIndex: 'basis_no', width: 140 },
  { key: 'effective', title: '生效时间', dataIndex: 'effective_from_text', width: 160 },
  { key: 'operator', title: '提交 / 审批 / 执行', dataIndex: 'operator_text', width: 200 }
]

const TYPE_LABEL: Readonly<Record<string, string>> = {
  MERCHANT: '商户费率',
  CHANNEL_COST: '通道成本',
  SP_PROFIT: '服务商分润'
}

const tableRows = computed(() =>
  filtered.value.map((row) => ({
    ...row,
    target_type_label: TYPE_LABEL[row.target_type] ?? row.target_type,
    effective_from_text: formatDateTime(row.effective_from),
    operator_text: `${row.submitted_by} / ${row.approved_by ?? '—'} / ${row.executed_by ?? '—'}`
  }))
)

const emptyText = computed(() =>
  status.value
    ? `当前筛选（${STATUS_TABS.find((tab) => tab.key === status.value)?.label ?? status.value}）下没有版本记录。切回「全部」可看 ${props.rows.length} 条。`
    : props.emptyText
)
</script>

<template>
  <div class="pane">
    <header class="ledger__head">
      <div>
        <h2 class="ledger__title">费率版本台账</h2>
        <p class="ledger__hint">
          每次调价生成新版本，<strong>旧版本永不覆盖、永不删除</strong>；
          订单按下单时刻快照计费，调价不重算历史订单。
        </p>
      </div>
    </header>

    <nav class="ledger__tabs" aria-label="版本状态筛选">
      <button
        v-for="tab in STATUS_TABS"
        :key="tab.key || 'all'"
        type="button"
        class="ledger__tab"
        :class="{ 'is-active': status === tab.key }"
        :aria-pressed="status === tab.key"
        @click="status = tab.key"
      >
        {{ tab.label }}
        <span v-if="tab.key" class="ledger__count tabular">
          {{ rows.filter((row) => row.status === tab.key).length }}
        </span>
        <span v-else class="ledger__count tabular">{{ rows.length }}</span>
      </button>
    </nav>

    <PayDataTable
      :columns="columns"
      :rows="tableRows"
      row-key="version_no"
      :empty-text="emptyText"
      empty-art
    >
      <template #bodyCell="{ column, record }">
        <span
          v-if="column.key === 'status'"
          class="tag"
          :class="`is-${rateStatusView(String(record.status ?? '')).tone}`"
        >
          {{ rateStatusView(String(record.status ?? '')).label }}
        </span>
        <span v-else-if="column.key === 'rate'" class="amount">{{ record.rate_display }}</span>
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

.ledger__head {
  padding: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.ledger__title {
  margin: 0 0 var(--space-1);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.ledger__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.ledger__hint strong {
  color: var(--ink-2);
  font-weight: 600;
}

.ledger__tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  padding: 3px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.ledger__tab {
  display: inline-flex;
  gap: var(--space-1);
  align-items: center;
  padding: 0 var(--space-3);
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  line-height: 26px;
  background: none;
  border: 0;
  border-radius: var(--radius-xs);
  cursor: pointer;
  transition:
    color var(--dur-1) var(--ease-out),
    background var(--dur-1) var(--ease-out);
}

.ledger__tab.is-active {
  color: var(--ink-1);
  font-weight: 500;
  background: var(--bg);
  box-shadow: var(--shadow-1);
}

.ledger__count {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.amount {
  font-variant-numeric: tabular-nums;
  font-weight: 500;
}

/* 与 PayStatusTag 视觉一致：软底胶囊、无描边（视觉规范 A3 / §5.5） */
.tag {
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

.tag.is-success {
  color: var(--up);
  background: var(--up-soft);
}

.tag.is-processing {
  color: var(--info);
  background: var(--info-soft);
}

.tag.is-warning {
  color: var(--warn);
  background: var(--warn-soft);
}

.tag.is-error {
  color: var(--down);
  background: var(--down-soft);
}
</style>
