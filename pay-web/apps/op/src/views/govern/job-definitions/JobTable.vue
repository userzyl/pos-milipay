<script setup lang="ts">
import { statusLabel } from '@pos-web/shared'
import { PayDataTable, type PayTableColumn } from '@pos-web/ui'
import {
  CATEGORY_LABEL,
  DIMENSION_LABEL,
  JOB_STATUS_LABEL,
  flagReason,
  jobConstraints,
  type JobDefinitionRow
} from '@/api/job-definition'

/**
 * 任务定义列表（`JobDefinitionsView` 子组件，需求 §15.4）。
 *
 * 列全部来自后端 `JobDefView`：category / financial / dimension / cron_expr /
 * timeout_seconds / alarm_group / exclusive_duty 等。后端没有 `shard_total`、
 * `last_run_at`、`readonly_flags`，所以不再展示这些假字段。
 *
 * 「约束」列由 `exclusive_duty` 与 `financial` 派生并解释中文原因，
 * 但只用朴素文本，不做彩色标签——约束是提示不是告警。
 */
const props = defineProps<{
  rows: readonly JobDefinitionRow[]
  loading: boolean
  errorText: string
  busy: boolean
  canDisable: boolean
  canEnable: boolean
  canCopy: boolean
  canEdit: boolean
  canExecute: boolean
}>()

const emit = defineEmits<{
  retry: []
  execute: [row: JobDefinitionRow]
  toggle: [row: JobDefinitionRow]
  copy: [row: JobDefinitionRow]
  edit: [row: JobDefinitionRow]
}>()

const columns: readonly PayTableColumn[] = [
  { key: 'job_code', title: '任务编码', dataIndex: 'job_code', width: 160 },
  { key: 'job_name', title: '任务名称', dataIndex: 'job_name', width: 200 },
  { key: 'category', title: '类别 category', dataIndex: 'category', width: 120 },
  { key: 'financial', title: '资金类', dataIndex: 'financial', width: 80 },
  { key: 'dimension', title: '分片维度', dataIndex: 'dimension', width: 120 },
  { key: 'cron_expr', title: 'cron（6 位）', dataIndex: 'cron_expr', width: 150 },
  { key: 'timeout_seconds', title: '超时（秒）', dataIndex: 'timeout_seconds', width: 100, align: 'right' },
  { key: 'retry_times', title: '重试', dataIndex: 'retry_times', width: 70, align: 'right' },
  { key: 'alarm_group', title: '告警组', dataIndex: 'alarm_group', width: 130 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'exclusive_duty', title: '唯一职责', dataIndex: 'exclusive_duty', width: 130 },
  { key: 'constraints', title: '约束', dataIndex: 'constraints', width: 240 }
]

function asRow(record: unknown): JobDefinitionRow {
  return record as JobDefinitionRow
}

function constraintsOf(record: unknown): readonly string[] {
  return jobConstraints(asRow(record))
}
</script>

<template>
  <PayDataTable
    :columns="columns"
    :rows="props.rows"
    row-key="job_code"
    :total="props.rows.length"
    :loading="props.loading"
    :error-text="props.errorText"
    empty-scene="filtered"
    empty-text="当前条件下没有任务定义。可清空关键字或放宽状态条件后重查；后端列表接口不接受筛选参数，筛选在页面内完成。"
    @retry="emit('retry')"
  >
    <template #bodyCell="{ column, record, text }">
      <template v-if="column.key === 'exclusive_duty'">
        <span v-if="record.exclusive_duty" class="duty-tag">
          {{ statusLabel('exclusiveDuty', String(record.exclusive_duty)) }}
        </span>
        <span v-else>—</span>
      </template>
      <template v-else-if="column.key === 'category'">
        {{ CATEGORY_LABEL[String(record.category ?? '')] ?? '未知类别' }}
      </template>
      <template v-else-if="column.key === 'financial'">
        {{ record.financial ? '是' : '否' }}
      </template>
      <template v-else-if="column.key === 'dimension'">
        {{ DIMENSION_LABEL[String(record.dimension ?? '')] ?? '未知维度' }}
      </template>
      <template v-else-if="column.key === 'status'">
        <span class="status" :class="String(record.status) === 'ENABLED' ? 'is-up' : 'is-neutral'">
          {{ JOB_STATUS_LABEL[String(record.status ?? '')] ?? '未知状态' }}
        </span>
      </template>
      <template v-else-if="column.key === 'cron_expr'">
        <span class="mono">{{ text }}</span>
      </template>
      <template v-else-if="column.key === 'exclusive_duty'">
        {{ record.exclusive_duty || '—' }}
      </template>
      <template v-else-if="column.key === 'constraints'">
        <span v-for="flag in constraintsOf(record)" :key="flag" class="flag" :title="flagReason(flag)">
          {{ flagReason(flag) }}
        </span>
        <span v-if="constraintsOf(record).length === 0" class="no-flag">无</span>
      </template>
      <template v-else>{{ text }}</template>
    </template>

    <template #actions="{ record }">
      <button
        v-if="props.canEdit"
        type="button"
        class="link-button"
        :disabled="props.busy"
        @click="emit('edit', asRow(record))"
      >
        改配置
      </button>
      <button
        v-if="props.canExecute && String(record.status) === 'ENABLED'"
        type="button"
        class="link-button"
        :disabled="props.busy"
        @click="emit('execute', asRow(record))"
      >
        执行
      </button>
      <button
        v-if="props.canDisable && String(record.status) === 'ENABLED'"
        type="button"
        class="link-button"
        :disabled="props.busy"
        @click="emit('toggle', asRow(record))"
      >
        停用
      </button>
      <button
        v-if="props.canEnable && String(record.status) === 'DISABLED'"
        type="button"
        class="link-button"
        :disabled="props.busy"
        @click="emit('toggle', asRow(record))"
      >
        启用
      </button>
      <button
        v-if="props.canCopy"
        type="button"
        class="link-button"
        :disabled="props.busy"
        @click="emit('copy', asRow(record))"
      >
        复制
      </button>
    </template>
  </PayDataTable>
</template>

<style scoped>
.status {
  display: inline-block;
  padding: 0 var(--space-2);
  font-weight: 500;
  font-size: var(--text-label);
  line-height: 22px;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.status.is-up {
  color: var(--up);
  background: var(--up-soft);
}

.status.is-neutral {
  color: var(--ink-3);
}

.mono {
  font-family: var(--font-mono);
  font-size: var(--text-label);
}

.flag {
  display: inline-block;
  padding: 0 6px;
  margin-right: 4px;
  color: var(--warn);
  font-size: 11px;
  line-height: 18px;
  background: var(--warn-soft);
  border-radius: var(--radius-sm);
}

.no-flag {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.link-button {
  padding: 0 6px 0 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: none;
  border: 0;
  cursor: pointer;
}

.link-button:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
}

/* 唯一职责标记：用 warning 底色是因为它的含义是"不可停用"，
 * 这是运营必须当心的约束，不是普通标签 */
.duty-tag {
  display: inline-block;
  padding: 2px 8px;
  color: var(--warn-ink, var(--ink-1));
  font-size: 12px;
  background: var(--warn-soft, var(--surface-2));
  border-radius: var(--radius-sm);
}
</style>
