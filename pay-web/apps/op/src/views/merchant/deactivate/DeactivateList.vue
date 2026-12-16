<script setup lang="ts">
import { computed } from 'vue'
import { formatDateTime } from '@pos-web/shared'
import {DictText,
  PayDataTable,
  PayQueryForm,
  PayStatStrip,
  type PayStatItem,
  type PayTableColumn
 } from '@pos-web/ui'
import { DEACTIVATE_STEP_META, DEACTIVATE_STATUS_LABEL, type DeactivateOrder } from '@/api/deactivate'

/**
 * 停用单列表（`DeactivateView` 子组件）。
 *
 * 列表与详情分开的理由：列表是"选哪一单"，详情是"这一单怎么推进"，
 * 两者的取数与生命周期完全不同；混在一个文件里两边都会膨胀。
 *
 * 「当前步骤」列必须带步骤名而不是裸数字：
 * `6` 会被读成"已完成六步"，实际含义是"当前停在第 6 步（已执行）"。
 * 六步链是本页的核心心智模型，数字离开语义就是错的。
 */
type FilterState = { status: string; subject_type: string; keyword: string }

const props = defineProps<{
  rows: readonly DeactivateOrder[]
  total: number
  loading: boolean
  errorText: string
  selectedNo: string
  filters: FilterState
}>()

const emit = defineEmits<{
  search: []
  reset: []
  open: [row: Record<string, unknown>]
  'update:filters': [value: FilterState]
}>()

// filters 由父组件持有：子组件只发更新事件，不直接改 prop 的子属性。
function onFilterInput(key: keyof FilterState, event: Event): void {
  const value = (event.target as HTMLInputElement | HTMLSelectElement).value
  emit('update:filters', { ...props.filters, [key]: value })
}

const columns: readonly PayTableColumn[] = [
  { key: 'order_no', title: '停用单号', dataIndex: 'order_no', width: 160 },
  { key: 'subject_name', title: '主体', dataIndex: 'subject_name', width: 180 },
  { key: 'subject_type', title: '主体类型', dataIndex: 'subject_type', width: 100 },
  { key: 'applicant', title: '申请人', dataIndex: 'applicant', width: 120 },
  { key: 'current_step', title: '当前步骤', dataIndex: 'current_step', width: 150 },
  {
    key: 'in_transit_count',
    title: '在途笔数',
    dataIndex: 'in_transit_count',
    width: 100,
    align: 'right'
  },
  {
    key: 'in_transit_amount_display',
    title: '在途金额',
    dataIndex: 'in_transit_amount_display',
    width: 130,
    align: 'right'
  },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'created_at', title: '提交时间', dataIndex: 'created_at', width: 160 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const pending = props.rows.filter((row) => row.status === 'PENDING').length
  const withTransit = props.rows.filter((row) => row.in_transit_count > 0).length
  return [
    {
      label: '作业中',
      value: String(pending),
      unit: '单',
      tone: pending > 0 ? ('warn' as const) : ('neutral' as const),
      hint: '审批通过前主体状态与交易能力都不变'
    },
    {
      label: '有待处理在途',
      value: String(withTransit),
      unit: '单',
      tone: withTransit > 0 ? ('down' as const) : ('neutral' as const),
      hint: '在途不必清零，但必须逐笔确认归属人'
    },
    {
      label: '已执行',
      value: String(props.rows.filter((row) => row.status === 'EXECUTED').length),
      unit: '单',
      hint: '执行后租户侧只读，四项能力仍可用'
    },
    { label: '命中总数', value: String(props.total), unit: '单', hint: '按当前筛选条件' }
  ]
})

function stepLabel(step: unknown): string {
  const no = Number(step)
  const meta = DEACTIVATE_STEP_META.find((item) => item.no === no)
  return meta ? meta.label : '—'
}
</script>

<template>
  <div class="list">
    <PayStatStrip :items="stats" label="停用作业概览" />

    <PayQueryForm :loading="props.loading" @search="emit('search')" @reset="emit('reset')">
      <label class="field">
        <span>状态</span>
        <select :value="props.filters.status" @change="onFilterInput('status', $event)">
          <option value="">全部状态</option>
          <option value="PENDING">作业中</option>
          <option value="EXECUTED">已停用</option>
          <option value="REJECTED">已驳回</option>
        </select>
      </label>
      <label class="field">
        <span>主体类型</span>
        <select :value="props.filters.subject_type" @change="onFilterInput('subject_type', $event)">
          <option value="">全部类型</option>
          <option value="SP">服务商</option>
          <option value="MCH">间连商户</option>
          <option value="DM">直连商户</option>
          <option value="TENANT">租户</option>
        </select>
      </label>
      <label class="field">
        <span>关键字（主体名称 / 编号）</span>
        <input
          :value="props.filters.keyword"
          placeholder="支持名称与编号"
          @input="onFilterInput('keyword', $event)"
        />
      </label>
    </PayQueryForm>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="props.rows"
      row-key="order_no"
      :total="props.total"
      :loading="props.loading"
      :error-text="props.errorText"
      :selected-key="props.selectedNo || null"
      empty-scene="filtered"
      empty-text="当前条件下没有停用单。停用单只能由服务商或商户发起申请，平台不代客发起；可清空关键字或放宽状态条件后重查。"
      @retry="emit('search')"
    >
      <template #bodyCell="{ column, record, text }">
        <DictText
          v-if="column.key === 'subject_type'"
          kind="subjectType"
          :code="record.subject_type as string | null | undefined"
        />
        <template v-else-if="column.key === 'status'">
          <span
            class="status"
            :class="String(record.status) === 'EXECUTED' ? 'is-neutral' : 'is-warn'"
          >
            {{ DEACTIVATE_STATUS_LABEL[String(record.status ?? '')] ?? '未知状态' }}
          </span>
        </template>
        <template v-else-if="column.key === 'current_step'">
          <span class="step-cell">
            <span class="step-cell__no">{{ record['current_step'] }}/6</span>
            <span class="step-cell__label">{{ stepLabel(record['current_step']) }}</span>
          </span>
        </template>
        <template v-else-if="column.key === 'in_transit_amount_display'">
          <span class="tabular">{{ text }}</span>
        </template>
        <template v-else-if="column.key === 'created_at'">
          {{ formatDateTime(record['created_at'] as string) }}
        </template>
        <template v-else>{{ text }}</template>
      </template>

      <template #actions="{ record }">
        <button type="button" class="link-button" @click="emit('open', record)">
          打开作业链
        </button>
      </template>
    </PayDataTable>
  </div>
</template>

<style scoped>
.list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-bottom: 14px;
}

.status.is-neutral {
  color: var(--ink-3);
}

.status.is-warn {
  color: var(--warn);
  font-weight: 600;
}

.step-cell {
  display: inline-flex;
  gap: 6px;
  align-items: baseline;
}

.step-cell__no {
  color: var(--ink-1);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.step-cell__label {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.tabular {
  font-variant-numeric: tabular-nums;
}

.link-button {
  padding: 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
