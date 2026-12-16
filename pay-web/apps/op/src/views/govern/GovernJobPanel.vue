<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { formatDateTime, displayValue, statusLabel } from '@pos-web/shared'
import {PayDataTable,
  PayStatStrip,
  PayStatusTag,
  type PayStatItem,
  type PayTableColumn
  } from '@pos-web/ui'
import {
  checkNotifyEndpoint,
  executeJob,
  fetchJobDefinitions,
  fetchNotifyMessages,
  finishJob,
  rerunJob,
  resendNotifyMessage,
  startJob,
  type JobDefinition,
  type NotifyMessage
} from '@/api/govern'
import { session } from '@/stores/instance'

/** P-OP-11 任务与通知：任务按定义触发/重跑（重跑需审批人与原因），通知按 messageNo 重发。 */
const auth = session().auth
const readonly = auth.readonly === true
const canJobRead = auth.can('job.definition.read')
const canExecute = auth.can('job.execute') && !readonly
const canStart = auth.can('job.start') && !readonly
const canRerun = auth.can('job.rerun') && !readonly
const canFinish = auth.can('job.finish') && !readonly
const canNotifyRead = auth.can('notify.message.read')
const canResend = auth.can('notify.message.resend') && !readonly
const canEndpoint = auth.can('notify.endpoint.write') && !readonly

const jobs = useList<JobDefinition>(fetchJobDefinitions)
const messages = useList<NotifyMessage>(() => fetchNotifyMessages({}))
const actionError = ref('')
const actionNote = ref('')
const saving = ref(false)
const shard = reactive({ shardNo: '0' })
const finishDraft = reactive({ jobNo: '', status: 'SUCCESS', total: '0', fail: '0', costMs: '0' })

const jobColumns: readonly PayTableColumn[] = [
  { key: 'code', title: '任务编码', dataIndex: 'code', width: 200 },
  { key: 'category', title: '分类', dataIndex: 'category', width: 120 },
  { key: 'financial', title: '资金类', dataIndex: 'financial', width: 90 },
  { key: 'dimension', title: '分片维度', dataIndex: 'dimension', width: 120 },
  { key: 'cron', title: '调度', dataIndex: 'cron', width: 150 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

const messageColumns: readonly PayTableColumn[] = [
  { key: 'message_no', title: '消息号', dataIndex: 'message_no', width: 170 },
  { key: 'event_type', title: '事件', dataIndex: 'event_type', width: 150 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'retry_count', title: '重试', dataIndex: 'retry_count', width: 70, align: 'right' },
  { key: 'next_retry_at', title: '下次重试', dataIndex: 'next_retry_at', width: 160 },
  { key: 'last_error', title: '最近错误', dataIndex: 'last_error', width: 220 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = messages.rows.value
  const failed = all.filter((row) => row.status === 'FAILED').length
  const pending = all.filter((row) => row.status === 'PENDING' || row.status === 'RETRYING').length
  return [
    { label: '任务定义', value: String(jobs.rows.value.length), unit: '个' },
    { label: '失败消息', value: String(failed), unit: '条', tone: failed > 0 ? 'down' : 'neutral' },
    { label: '待外发', value: String(pending), unit: '条', tone: pending > 0 ? 'warn' : 'neutral' }
  ]
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function run(action: () => Promise<void>, note: string): Promise<void> {
  actionError.value = ''
  actionNote.value = ''
  saving.value = true
  try {
    await action()
    actionNote.value = note
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

function doExecute(row: Record<string, unknown>): void {
  const code = String(row['code'] ?? '')
  if (!window.confirm(`立即执行 ${code}？资金类任务会按财务口径记账。`)) return
  void run(() => executeJob(code, Number(shard.shardNo || 0)), `${code} 已触发`)
}

function doStart(row: Record<string, unknown>): void {
  const code = String(row['code'] ?? '')
  void run(() => startJob(code, Number(shard.shardNo || 0)), `${code} 已登记启动`)
}

function doFinish(): void {
  if (!finishDraft.jobNo) {
    actionError.value = '结束任务需要 jobNo'
    return
  }
  void run(
    () =>
      finishJob(
        finishDraft.jobNo,
        finishDraft.status,
        Number(finishDraft.total || 0),
        Number(finishDraft.fail || 0),
        Number(finishDraft.costMs || 0)
      ),
    `${finishDraft.jobNo} 已回填结果`
  )
}

function doRerun(): void {
  const jobNo = window.prompt('重跑的任务实例号（jobNo）：') ?? ''
  if (!jobNo) return
  const approver = window.prompt('审批人：') ?? ''
  if (!approver) return
  const reason = window.prompt('重跑原因：') ?? ''
  if (!reason) return
  void run(() => rerunJob(jobNo, approver, reason), `${jobNo} 已提交重跑`)
}

async function doResend(row: Record<string, unknown>): Promise<void> {
  const messageNo = String(row['message_no'] ?? '')
  await run(async () => {
    await resendNotifyMessage(messageNo)
    await messages.load()
  }, `${messageNo} 已重发`)
}

async function doEndpointCheck(): Promise<void> {
  await run(async () => {
    await checkNotifyEndpoint()
    await messages.load()
  }, '回调地址连通性检查已发起')
}

onMounted(() => {
  if (canJobRead) void jobs.load()
  if (canNotifyRead) void messages.load()
})
</script>

<template>
  <div class="panel">
    <PayStatStrip :items="stats" label="任务与通知概览" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionNote" class="panel__note is-ok" role="status">{{ actionNote }}</p>

    <section v-if="canJobRead" class="block">
      <header class="block__header">
        <h2 class="block__title">任务定义</h2>
        <div class="block__tools">
          <label class="field">
            <span>分片号</span>
            <input v-model="shard.shardNo" inputmode="numeric" />
          </label>
          <button v-if="canFinish" type="button" class="button is-ghost" @click="doFinish">
            回填结果
          </button>
          <button v-if="canRerun" type="button" class="button is-ghost" @click="doRerun">
            重跑
          </button>
        </div>
      </header>

      <div v-if="canFinish" class="form-grid">
        <label class="field"><span>jobNo</span><input v-model="finishDraft.jobNo" /></label>
        <label class="field">
          <span>结果</span>
          <select v-model="finishDraft.status">
            <option value="SUCCESS">成功</option>
            <option value="PARTIAL">部分成功</option>
            <option value="FAILED">失败</option>
          </select>
        </label>
        <label class="field"
          ><span>总数</span><input v-model="finishDraft.total" inputmode="numeric"
        /></label>
        <label class="field"
          ><span>失败数</span><input v-model="finishDraft.fail" inputmode="numeric"
        /></label>
        <label class="field"
          ><span>耗时 ms</span><input v-model="finishDraft.costMs" inputmode="numeric"
        /></label>
      </div>

      <PayDataTable
        :columns="jobColumns"
        :rows="jobs.rows.value"
        row-key="code"
        :state="jobs.status.value"
        :loading="jobs.status.value === 'loading'"
        :error-text="jobs.errorMessage.value"
        empty-text="没有任务定义"
        readonly
        @retry="jobs.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'financial'">
            {{ record.financial ? '是' : '否' }}
          </span>
          <span v-else-if="column.key === 'code'" class="cell-code">
            <span class="cell-code__name">{{ statusLabel('jobCode', String(record.code)) }}</span>
            <code class="cell-code__raw">{{ record.code }}</code>
          </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'job_code' || column.key === 'task_code'"
          dict="jobCode"
          :code="String(record[column.key] ?? '')"
        />
        <span v-else-if="column.key === 'code'" class="cell-code">
          <span class="cell-code__name">{{ statusLabel('jobCode', String(record.code)) }}</span>
          <code class="cell-code__raw">{{ record.code }}</code>
        </span>
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>

        <template #actions="{ record }">
          <button
            v-if="canExecute"
            type="button"
            class="link-button"
            :disabled="saving"
            @click="doExecute(record)"
          >
            执行
          </button>
          <button
            v-if="canStart"
            type="button"
            class="link-button"
            :disabled="saving"
            @click="doStart(record)"
          >
            启动
          </button>
        </template>
      </PayDataTable>
    </section>

    <section v-if="canNotifyRead" class="block">
      <header class="block__header">
        <h2 class="block__title">通知外发</h2>
        <button
          v-if="canEndpoint"
          type="button"
          class="button is-ghost"
          :disabled="saving"
          @click="doEndpointCheck"
        >
          检查回调地址
        </button>
      </header>
      <PayDataTable
        :columns="messageColumns"
        :rows="messages.rows.value"
        row-key="message_no"
        :state="messages.status.value"
        :loading="messages.status.value === 'loading'"
        :error-text="messages.errorMessage.value"
        empty-text="没有外发消息"
        @retry="messages.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'next_retry_at'">
            {{ formatDateTime(record.next_retry_at as string | null) }}
          </span>
          <PayStatusTag
            v-else-if="column.key === 'status'"
            kind="notify"
            :code="String(record.status ?? '')"
          />
          <PayStatusTag
          v-else-if="column.key === 'job_code' || column.key === 'task_code'"
          dict="jobCode"
          :code="String(record[column.key] ?? '')"
        />
        <span v-else-if="column.key === 'code'" class="cell-code">
          <span class="cell-code__name">{{ statusLabel('jobCode', String(record.code)) }}</span>
          <code class="cell-code__raw">{{ record.code }}</code>
        </span>
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>

        <template #actions="{ record }">
          <button
            v-if="canResend"
            type="button"
            class="link-button"
            :disabled="saving"
            @click="doResend(record)"
          >
            重发
          </button>
        </template>
      </PayDataTable>
    </section>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.block {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.block__header {
  display: flex;
  justify-content: space-between;
  align-items: end;
  gap: 16px;
  flex-wrap: wrap;
}

.block__title {
  margin: 0;
  font-size: 17px;
}

.block__tools {
  display: flex;
  gap: 10px;
  align-items: end;
}

.panel__note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.panel__note.is-ok {
  color: var(--up);
}

.button {
  height: 32px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 12px;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
</style>
