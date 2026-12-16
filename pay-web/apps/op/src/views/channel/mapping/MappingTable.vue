<script setup lang="ts">
import { formatDateTime } from '@pos-web/shared'
import { PayDataTable, type PayTableColumn } from '@pos-web/ui'
import type { MappingRow } from '@/api/mapping'
import { platformNoHit, rowFlags, type RowFlag } from './mapping-anomaly'

/**
 * 映射台账列表（需求 §4.13.5）。
 *
 * 异常不放在"备注"里，而是**直接标在出问题的那个单元格上**：
 * 子商户号命中平台号段就把该格标红，一商户多号就标红商户号列。
 * 因为运营扫这张表时眼睛停在编号列，不在最右边的自检列。
 */
const props = defineProps<{
  rows: readonly MappingRow[]
  total: number
  page: number
  pageSize: number
  loading: boolean
  errorText: string
  state: 'loading' | 'ready' | 'empty' | 'error'
  multi: ReadonlyMap<string, readonly string[]>
  ownerCounts: ReadonlyMap<string, number>
}>()

const emit = defineEmits<{ retry: []; 'page-change': [page: number, pageSize: number] }>()

const columns: readonly PayTableColumn[] = [
  { key: 'mapping_no', title: '映射号', dataIndex: 'mapping_no', width: 120 },
  { key: 'mch_no', title: '平台商户号', dataIndex: 'mch_no', width: 140 },
  { key: 'mch_name', title: '商户名称', dataIndex: 'mch_name', width: 150 },
  { key: 'sp_name', title: '归属服务商', dataIndex: 'sp_name', width: 150 },
  { key: 'channel_name', title: '渠道', dataIndex: 'channel_name', width: 110 },
  { key: 'source_no', title: '号源', dataIndex: 'source_no', width: 100 },
  { key: 'sub_mch_id', title: '渠道子商户号', dataIndex: 'sub_mch_id', width: 170 },
  { key: 'apply_no', title: '进件单号', dataIndex: 'apply_no', width: 150 },
  { key: 'receipt_no', title: '渠道回执号', dataIndex: 'receipt_no', width: 160 },
  { key: 'flags', title: '自检', dataIndex: 'flags', width: 220 },
  { key: 'bound_at', title: '绑定时间', dataIndex: 'bound_at', width: 160 }
]

function flagsOf(row: MappingRow): readonly RowFlag[] {
  return rowFlags(row, props.multi, props.ownerCounts)
}

function onInnerPageChange(next: number, size: number): void {
  emit('page-change', next, size)
}
</script>

<template>
  <PayDataTable
    :columns="columns"
    :rows="rows"
    row-key="mapping_no"
    :total="total"
    :page="page"
    :page-size="pageSize"
    :state="state"
    :loading="loading"
    :error-text="errorText"
    :readonly="true"
    empty-scene="notOpened"
    empty-text="当前条件下没有映射记录。映射由进件报备成功后才产生：商户进件通过并取得渠道回执后才会出现在这里；若刚提交进件，请等渠道回执下发（平台「已提交」不等于渠道「已开通」）。"
    @retry="emit('retry')"
    @page-change="onInnerPageChange"
  >
    <template #bodyCell="{ column, record, text }">
      <template v-if="column.key === 'mch_no'">
        <span class="mono" :class="{ 'is-bad': multi.has(String(record.mch_no ?? '')) }">{{ text }}</span>
      </template>
      <template v-else-if="column.key === 'sub_mch_id'">
        <span class="mono" :class="{ 'is-bad': platformNoHit(String(record.sub_mch_id ?? '')) }">
          {{ text }}
        </span>
        <span v-if="platformNoHit(String(record.sub_mch_id ?? ''))" class="cell-note is-bad">
          命中平台号段
        </span>
      </template>
      <template v-else-if="column.key === 'receipt_no'">
        <span v-if="record.receipt_no" class="mono">{{ text }}</span>
        <span v-else class="cell-note is-warn">无回执，不得下单</span>
      </template>
      <template v-else-if="column.key === 'flags'">
        <span v-if="flagsOf(record as unknown as MappingRow).length === 0" class="cell-note">—</span>
        <span
          v-for="flag in flagsOf(record as unknown as MappingRow)"
          :key="flag.label"
          class="chip"
          :class="flag.severe ? 'is-bad' : 'is-warn'"
        >
          {{ flag.label }}
        </span>
      </template>
      <template v-else-if="column.key === 'bound_at'">
        <span class="mono">{{ formatDateTime(String(record.bound_at ?? '')) }}</span>
      </template>
      <template v-else>{{ text }}</template>
    </template>
  </PayDataTable>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: var(--text-label);
}

.mono.is-bad {
  color: var(--down);
  font-weight: 600;
}

.cell-note {
  margin-left: var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.cell-note.is-bad {
  color: var(--down);
  font-weight: 600;
}

.cell-note.is-warn {
  color: var(--warn);
}

.chip {
  display: inline-block;
  padding: 0 var(--space-2);
  margin: 2px var(--space-1) 2px 0;
  font-size: var(--text-label-sm);
  line-height: 20px;
  white-space: nowrap;
  border-radius: var(--radius-pill);
}

.chip.is-bad {
  color: var(--down);
  background: var(--down-soft);
}

.chip.is-warn {
  color: var(--warn);
  background: var(--warn-soft);
}
</style>
