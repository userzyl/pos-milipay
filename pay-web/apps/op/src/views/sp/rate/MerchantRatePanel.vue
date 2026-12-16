<script setup lang="ts">
import { computed, ref } from 'vue'
import { PayDataTable, PayQueryForm, type PayTableColumn } from '@pos-web/ui'
import type { MerchantRateView, RateVersion } from '@/api/rate'
import { checkRateIdentity, formatBp } from '@/api/rate-rules'
import { session } from '@/stores/instance'
import { cell } from '../../table-cell'
import RateChangeDrawer from './RateChangeDrawer.vue'
import PendingRateList from './PendingRateList.vue'
import BatchRateForm from './BatchRateForm.vue'

/**
 * 商户费率页签：三级树（服务商 → 商户 → 维度）+ 恒等式列 + 调价入口。
 *
 * 两处刻意的取舍：
 * 1. **成本三列按权限出现**——服务商与商户侧永远看不到通道成本（§4.1、§5.7.1），
 *    所以列定义是 computed 而不是常量，不是"渲染了再隐藏"；
 * 2. **恒等式做成列**而不是提示条：一眼扫过去能看出哪几行不成立，
 *    比"点进详情才知道"快得多，也让"调一个数凑平"这种操作没有藏身处。
 */
const props = defineProps<{
  rows: readonly MerchantRateView[]
  versions: readonly RateVersion[]
}>()

const emit = defineEmits<{ refresh: [] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canTrial = auth.can('rate.version.trial') && !readonly
const canSeeCost = auth.can('channel.cost.read')

const keyword = ref('')
const editing = ref<MerchantRateView | null>(null)

const filtered = computed(() => {
  const needle = keyword.value.trim().toLowerCase()
  if (!needle) return props.rows
  return props.rows.filter(
    (row) =>
      row.mch_name.toLowerCase().includes(needle) ||
      row.mch_no.toLowerCase().includes(needle) ||
      row.sp_name.toLowerCase().includes(needle)
  )
})

const columns = computed<readonly PayTableColumn[]>(() => {
  const base: PayTableColumn[] = [
    { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 130 },
    { key: 'mch_name', title: '商户名称', dataIndex: 'mch_name', width: 150 },
    { key: 'sp_name', title: '归属服务商', dataIndex: 'sp_name', width: 180 },
    { key: 'dimension', title: '费率维度', dataIndex: 'dimension_value', width: 140 },
    { key: 'rate', title: '商户费率', dataIndex: 'rate_display', width: 110, align: 'right' }
  ]
  if (canSeeCost) {
    base.push(
      { key: 'cost', title: '通道成本', dataIndex: 'cost_display', width: 110, align: 'right' },
      { key: 'sp_profit', title: '服务商分润', dataIndex: 'sp_display', width: 110, align: 'right' },
      { key: 'keep', title: '平台留存', dataIndex: 'keep_display', width: 110, align: 'right' }
    )
  }
  base.push(
    { key: 'identity', title: '恒等式', dataIndex: 'identity', width: 90, align: 'center' },
    { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
  )
  return base
})

const tableRows = computed(() =>
  filtered.value.map((row) => {
    const identity = checkRateIdentity({
      mch_rate_bp: row.rate_bp,
      cost_bp: row.cost_bp,
      sp_profit_bp: row.sp_profit_bp,
      platform_keep_bp: row.platform_keep_bp
    })
    return {
      ...row,
      cost_display: canSeeCost ? formatBp(row.cost_bp) : '—',
      sp_display: canSeeCost ? formatBp(row.sp_profit_bp) : '—',
      keep_display: canSeeCost ? formatBp(row.platform_keep_bp) : '—',
      identity: identity.holds ? '成立' : '不成立'
    }
  })
)

const emptyText = computed(() =>
  keyword.value
    ? `没有符合「${keyword.value}」的商户费率。清空关键字可看全部 ${props.rows.length} 个商户。`
    : '还没有任何商户费率记录。商户完成进件并绑定号源后，平台会按合同生成初始费率版本。'
)

function openDrawer(row: Record<string, unknown>): void {
  const hit = props.rows.find((item) => item.mch_no === row['mch_no'])
  if (hit) editing.value = hit
}
</script>

<template>
  <div class="pane">
    <PayQueryForm @search="() => undefined" @reset="keyword = ''">
      <label class="field">
        <span>商户 / 服务商关键字</span>
        <input v-model="keyword" placeholder="商户名称、商户号或服务商" />
      </label>
      <p v-if="!canSeeCost" class="pane__hint">
        当前账号看不到通道成本与平台留存列——成本仅平台可见，服务商只显示结果费率。
      </p>
    </PayQueryForm>

    <PayDataTable
      :searchable="false" :columns="columns" :rows="tableRows" row-key="mch_no" :empty-text="emptyText">
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'identity'">
          <span :class="record.identity === '成立' ? 'is-ok' : 'is-bad'">{{ record.identity }}</span>
        </span>
        <span
          v-else-if="column.key === 'rate' || column.key === 'cost'"
          class="amount"
        >{{ record[column.key === 'rate' ? 'rate_display' : 'cost_display'] }}</span>
        <span v-else-if="column.key === 'sp_profit'" class="amount">{{ record.sp_display }}</span>
        <span v-else-if="column.key === 'keep'" class="amount">{{ record.keep_display }}</span>
        <span v-else>{{ cell(record, column) ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button type="button" class="link-button" @click="openDrawer(record)">
          {{ canTrial ? '调价' : '查看' }}
        </button>
      </template>
    </PayDataTable>

    <PendingRateList :rows="versions" @refresh="emit('refresh')" />
    <BatchRateForm @refresh="emit('refresh')" />

    <RateChangeDrawer
      :key="editing?.mch_no ?? 'none'"
      :target="editing"
      @close="editing = null"
      @submitted="editing = null"
    />
  </div>
</template>

<style scoped>
.pane {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  margin-top: var(--space-4);
}

.pane__hint {
  flex-basis: 100%;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.is-ok {
  color: var(--up);
  font-size: var(--text-label);
}

.is-bad {
  color: var(--down);
  font-size: var(--text-label);
}

.amount {
  font-variant-numeric: tabular-nums;
  font-weight: 500;
}
</style>
