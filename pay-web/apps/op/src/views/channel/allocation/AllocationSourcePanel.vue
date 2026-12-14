<script setup lang="ts">
import { computed } from 'vue'
import { formatFen } from '@pos-web/shared'
import { PayDataTable, PayStatusTag, type PayTableColumn } from '@pos-web/ui'
import type { AllocationBySource, AllocationRow } from '@/api/allocation'

/**
 * 分配视图 · 按号源（视角一，GET /v1/admin/source/allocations + /allocation/quota）。
 *
 * 回答「这个号源服务哪些商户、分配了多少额度、还剩多少」。
 * 只读；写动作在「机动池与回收」页签。
 *
 * 后端分配 VO 没有 in_transit_fen / open_refund_count：这里明确披露，
 * 回收时服务端会校验在途并原样返回 blocked_reason，不伪造数字。
 */
const props = defineProps<{
  rows: readonly AllocationBySource[]
  detailRows: readonly AllocationRow[]
  readonly: boolean
}>()

const emit = defineEmits<{ refresh: [] }>()

const columns: readonly PayTableColumn[] = [
  { key: 'source_no', title: '号源', dataIndex: 'source_no', width: 110 },
  { key: 'source_name', title: '名称', dataIndex: 'source_name', width: 180 },
  { key: 'channel_name', title: '渠道', dataIndex: 'channel_name', width: 110 },
  { key: 'total_display', title: '总池', dataIndex: 'total_display', width: 130, align: 'right' },
  { key: 'allocated_display', title: '已分配', dataIndex: 'allocated_display', width: 130, align: 'right' },
  { key: 'reserve_display', title: '机动池', dataIndex: 'reserve_display', width: 120, align: 'right' },
  { key: 'remaining_display', title: '剩余可分配', dataIndex: 'remaining_display', width: 140, align: 'right' },
  { key: 'merchant_count', title: '服务商户', dataIndex: 'merchant_count', width: 100, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 }
]

const detailColumns: readonly PayTableColumn[] = [
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 150 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 90 },
  { key: 'source_no', title: '号源', dataIndex: 'source_no', width: 110 },
  { key: 'scene', title: '场景', dataIndex: 'scene', width: 120 },
  { key: 'allocated_display', title: '分配额度', dataIndex: 'allocated_display', width: 130, align: 'right' },
  { key: 'used_display', title: '已用', dataIndex: 'used_display', width: 130, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 }
]

const sourceRows = computed(() =>
  props.rows.map((row) => ({
    ...row,
    total_display: formatFen(row.total_quota_fen),
    allocated_display: formatFen(row.allocated_fen),
    reserve_display: formatFen(row.reserve_fen),
    remaining_display: formatFen(row.remaining_fen)
  }))
)

const detailRows = computed(() =>
  props.detailRows.map((row) => ({
    ...row,
    row_key: `${row.source_no}|${row.tenant_id}|${row.mch_no}|${row.scene ?? 'ALL'}`,
    allocated_display: formatFen(row.allocated_fen),
    used_display: formatFen(row.used_fen)
  }))
)
</script>

<template>
  <section class="panel">
    <p class="panel__disclosure">
      后端分配关系不返回在途字段。「有在途不得回收」由服务端在回收时校验；被拒时会原样返回
      <code>blocked_reason</code>（含在途笔数与金额），界面不会自行编造在途金额。
    </p>

    <PayDataTable
      :columns="columns"
      :rows="sourceRows"
      row-key="source_no"
      :total="sourceRows.length"
      :readonly="readonly"
      empty-text="当前没有可分配的号源。号源由平台开通后才会进入额度池；若已开通仍为空，请检查号源状态。"
      @retry="emit('refresh')"
    >
      <template #bodyCell="{ column, text }">
        <template v-if="column.key === 'status'">
          <PayStatusTag :code="String(text)" kind="source" />
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>

    <h3 class="panel__sub">商户分配明细</h3>
    <PayDataTable
      :columns="detailColumns"
      :rows="detailRows"
      row-key="row_key"
      :total="detailRows.length"
      empty-text="还没有任何商户级分配关系。商户进件通过后可按场景建立分配关系，也可以在本页手动分配额度。"
    >
      <template #bodyCell="{ column, text }">
        <template v-if="column.key === 'status'">
          <PayStatusTag :code="String(text)" kind="source" />
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.panel__sub {
  margin: 8px 0 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.panel__disclosure {
  max-width: 88ch;
  padding: 10px 12px;
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.6;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.panel__disclosure code {
  font-family: var(--font-mono);
}
</style>
