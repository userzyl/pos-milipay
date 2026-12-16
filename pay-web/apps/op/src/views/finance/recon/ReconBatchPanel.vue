<script setup lang="ts">
import { displayValue } from '@pos-web/shared'
import { computed, onMounted } from 'vue'
import { useList } from '@pos-web/access'

import {PayAmount, PayDataTable, type PayTableColumn, PayStatusTag   } from '@pos-web/ui'
import { fetchReconBatches, type ReconBatchView } from '@/api/settle'

/**
 * 对账批次（汇总层，需求 §11.1 双层对账的第一层）。
 *
 * 为什么这一层必须单独存在：明细层看的是"哪一笔对不上"，
 * 汇总层看的是"这批对账到底跑完没有、差几笔"。
 * 只有明细层时，运营无法判断"差异是已经收敛了，还是对账根本没跑"——
 * 这两种情况在明细列表上看起来都是"差异很少"。
 *
 * 三个数字必须同时可见（platform_cnt / matched_cnt / diff_cnt），
 * 缺一个就无法判断是"平台漏单"还是"渠道多单"。
 */
const { rows, status, errorMessage, load } = useList<ReconBatchView>(() => fetchReconBatches())

const columns: readonly PayTableColumn[] = [
  { key: 'batch_no', title: '批次号', dataIndex: 'batch_no', width: 170 },
  { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 110 },
  { key: 'settle_date', title: '结算日', dataIndex: 'settle_date', width: 120 },
  { key: 'round_no', title: '轮次', dataIndex: 'round_no', width: 80, align: 'right' },
  { key: 'platform_cnt', title: '平台笔数', dataIndex: 'platform_cnt', width: 110, align: 'right' },
  { key: 'matched_cnt', title: '匹配', dataIndex: 'matched_cnt', width: 90, align: 'right' },
  { key: 'diff_cnt', title: '差异', dataIndex: 'diff_cnt', width: 90, align: 'right' },
  { key: 'platform_amount', title: '平台金额', dataIndex: 'platform_amount', width: 140, align: 'right' },
  { key: 'channel_amount', title: '渠道金额', dataIndex: 'channel_amount', width: 140, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 120 }
]

/** 状态文案：对账批次只有"已匹配"与"有差异待处理"两种实质状态。 */
function batchStatusText(code: string): string {
  if (code === 'MATCHED') return '已匹配'
  if (code === 'DIFF_PENDING') return '有差异待处理'
  if (code === 'RUNNING') return '对账中'
  return code || '—'
}

const summary = computed(() => {
  const all = rows.value
  const diffBatch = all.filter((row) => row.diff_cnt > 0).length
  return { total: all.length, diffBatch }
})

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="batch">
    <header class="batch__head">
      <h3 class="batch__title">对账批次（汇总层）</h3>
      <p class="batch__hint">
        共 {{ summary.total }} 批，其中 {{ summary.diffBatch }} 批存在差异。
        汇总层回答"这批对账跑完没有"，明细层回答"哪一笔对不上"，两层都要看。
      </p>
    </header>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="batch_no"
      :state="status"
      :total="rows.length"
      :loading="status === 'loading'"
      :error-text="errorMessage"
      empty-text="还没有对账批次：渠道日切对账单送达并跑完首轮对账后才会产生"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount
          v-if="['platform_amount', 'channel_amount'].includes(String(column.key))"
          :amount-fen="Number(record[column.key] ?? 0)"
        />
        <span v-else-if="column.key === 'status'" class="batch__status">
          {{ batchStatusText(String(record.status ?? '')) }}
        </span>
        <span v-else-if="column.key === 'diff_cnt'" :class="Number(record.diff_cnt) > 0 ? 'is-bad' : ''">
          {{ record.diff_cnt ?? 0 }}
        </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.batch {
  margin-bottom: var(--space-5);
}

.batch__head {
  margin-bottom: var(--space-3);
}

.batch__title {
  margin: 0 0 var(--space-1);
  font-size: var(--font-size-md);
  font-weight: 600;
}

.batch__hint {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-sm);
}

.batch__status {
  white-space: nowrap;
}

.is-bad {
  color: var(--color-warn);
  font-weight: 600;
}
</style>
