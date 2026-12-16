<script setup lang="ts">
import { formatDate } from '@pos-web/shared'
import { PayDataTable, type PayTableColumn } from '@pos-web/ui'
import {
  ANNUAL_CHECK_LABEL,
  QUALIFICATION_TYPES,
  daysToExpire,
  type QualificationRow
} from '@/api/qualification'

/**
 * 资质台账表格（`QualificationsView` 子组件，需求 §6.12）。
 *
 * 「到期」列必须给出**天数**而不是只标红：运营需要据此排续期排期，
 * "已过期"和"还有 3 天"的处理紧迫度完全不同。
 *
 * 「年检」独立成列：年检逾期与证件过期的处置路径不同（前者补办年检，
 * 后者换证），合并会让人补错材料。
 */
const props = defineProps<{
  rows: readonly QualificationRow[]
  loading: boolean
  errorText: string
  busy: boolean
  canReview: boolean
}>()

const emit = defineEmits<{
  retry: []
  review: [payload: { row: QualificationRow; decision: 'APPROVE' | 'REJECT' }]
}>()

/** 资质类型 code → 中文。用 meta 数组建映射，不再维护第二份字典。 */
const TYPE_LABEL: Readonly<Record<string, string>> = Object.fromEntries(
  QUALIFICATION_TYPES.map((item) => [item.code, item.label])
)

const STATUS_LABEL: Readonly<Record<string, string>> = {
  VALID: '有效',
  EXPIRING: '即将到期',
  EXPIRED: '已过期',
  PENDING_REVIEW: '待审核',
  REJECTED: '已驳回'
}

const columns: readonly PayTableColumn[] = [
  { key: 'mch_name', title: '商户', dataIndex: 'mch_name', width: 170 },
  { key: 'qual_type', title: '资质类型', dataIndex: 'qual_type', width: 170 },
  { key: 'cert_no', title: '证号', dataIndex: 'cert_no', width: 200 },
  { key: 'issuer', title: '发证机关', dataIndex: 'issuer', width: 200 },
  { key: 'valid_to', title: '有效期至', dataIndex: 'valid_to', width: 120 },
  { key: 'warn', title: '到期', dataIndex: 'warn', width: 120 },
  { key: 'annual_check', title: '年检', dataIndex: 'annual_check', width: 100 },
  { key: 'version', title: '版本', dataIndex: 'version', width: 70, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 }
]

function warnOf(row: QualificationRow): { text: string; tone: string } {
  const days = daysToExpire(row.valid_to)
  if (days === null) return { text: '—', tone: 'neutral' }
  if (days < 0) return { text: `已过期 ${Math.abs(days)} 天`, tone: 'down' }
  if (days <= 30) return { text: `${days} 天后到期`, tone: 'warn' }
  return { text: '有效', tone: 'neutral' }
}
</script>

<template>
  <PayDataTable
    :columns="columns"
    :rows="props.rows"
    row-key="qual_no"
    :total="props.rows.length"
    :loading="props.loading"
    :error-text="props.errorText"
    empty-scene="filtered"
    empty-text="当前条件下没有资质记录。商户进件时会提交首批资质；若刚进件仍为空，请确认提交是否已完成。"
    @retry="emit('retry')"
  >
    <template #bodyCell="{ column, record, text }">
      <template v-if="column.key === 'qual_type'">
        {{ TYPE_LABEL[String(record.qual_type ?? '')] ?? '未知类型' }}
      </template>
      <template v-else-if="column.key === 'cert_no'">
        <span class="mono">{{ text }}</span>
      </template>
      <template v-else-if="column.key === 'valid_to'">
        {{ formatDate(String(record.valid_to ?? '')) }}
      </template>
      <template v-else-if="column.key === 'warn'">
        <span :class="`warn is-${warnOf(record as unknown as QualificationRow).tone}`">
          {{ warnOf(record as unknown as QualificationRow).text }}
        </span>
      </template>
      <template v-else-if="column.key === 'annual_check'">
        {{ ANNUAL_CHECK_LABEL[String(record.annual_check ?? '')] ?? '未核验' }}
      </template>
      <template v-else-if="column.key === 'status'">
        <span :class="`status is-${String(record.status ?? '').toLowerCase().replace(/_/g, '-')}`">
          {{ STATUS_LABEL[String(record.status ?? '')] ?? '未知状态' }}
        </span>
      </template>
      <template v-else>{{ text }}</template>
    </template>

    <template #actions="{ record }">
      <template v-if="props.canReview && String(record.status) === 'PENDING_REVIEW'">
        <button
          type="button"
          class="link-button"
          :disabled="props.busy"
          @click="emit('review', { row: record as unknown as QualificationRow, decision: 'APPROVE' })"
        >
          通过
        </button>
        <button
          type="button"
          class="link-button is-danger"
          :disabled="props.busy"
          @click="emit('review', { row: record as unknown as QualificationRow, decision: 'REJECT' })"
        >
          驳回
        </button>
      </template>
    </template>
  </PayDataTable>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: var(--text-label);
}

.warn.is-down,
.status.is-expired,
.status.is-rejected {
  color: var(--down);
  font-weight: 600;
}

.warn.is-warn,
.status.is-expiring {
  color: var(--warn);
  font-weight: 600;
}

.warn.is-neutral {
  color: var(--ink-3);
}

.status.is-valid {
  color: var(--up);
}

.status.is-pending-review {
  color: var(--ink-2);
}

.link-button {
  padding: 0 8px 0 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: none;
  border: 0;
  cursor: pointer;
}

.link-button.is-danger {
  color: var(--down);
}

.link-button:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
}
</style>
