<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { formatDateTime, displayValue } from '@pos-web/shared'
import {PayDataTable,
  PayStatStrip,
  PayStatusTag,
  type PayStatItem,
  type PayTableColumn
  } from '@pos-web/ui'
import { ackAlert, fetchAlerts, fetchTickets, type AlertRecord, type TicketRow } from '@/api/govern'
import { session } from '@/stores/instance'

/** P-OP-11 告警与工单：告警确认留处理人；工单只读看 SLA 是否超时。 */
const auth = session().auth
const readonly = auth.readonly === true
const canAlertRead = auth.can('gov.alert.read')
const canAck = auth.can('gov.alert.write') && !readonly
const canTicket = auth.can('gov.ticket.read')

const level = ref('')
const alerts = useList<AlertRecord>(() => fetchAlerts({ level: level.value || undefined }))
const tickets = useList<TicketRow>(() => fetchTickets({}))
const actionError = ref('')
const saving = ref('')

const alertColumns: readonly PayTableColumn[] = [
  { key: 'alert_no', title: '告警号', dataIndex: 'alert_no', width: 160 },
  { key: 'level', title: '级别', dataIndex: 'level', width: 90 },
  { key: 'rule_code', title: '规则', dataIndex: 'rule_code', width: 150 },
  { key: 'object_ref', title: '对象', dataIndex: 'object_ref', width: 160 },
  { key: 'fired_at', title: '触发时间', dataIndex: 'fired_at', width: 160 },
  { key: 'handler', title: '处理人', dataIndex: 'handler', width: 100 },
  { key: 'acked_at', title: '确认时间', dataIndex: 'acked_at', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 100 }
]

const ticketColumns: readonly PayTableColumn[] = [
  { key: 'ticket_no', title: '工单号', dataIndex: 'ticket_no', width: 150 },
  { key: 'subject', title: '主题', dataIndex: 'subject', width: 240 },
  { key: 'ticket_type', title: '类型', dataIndex: 'ticket_type', width: 110 },
  { key: 'priority', title: '优先级', dataIndex: 'priority', width: 90 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'assignee', title: '处理人', dataIndex: 'assignee', width: 100 },
  { key: 'first_resp_deadline', title: '首响截止', dataIndex: 'first_resp_deadline', width: 160 },
  { key: 'sla_ok', title: 'SLA', dataIndex: 'sla_ok', width: 80 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const rows = alerts.rows.value
  const pending = rows.filter((row) => !row.acked_at).length
  const critical = rows.filter((row) => row.level === 'P0' || row.level === 'P1').length
  const slaBreach = tickets.rows.value.filter((row) => row.sla_ok === 0).length
  return [
    {
      label: '待确认告警',
      value: String(pending),
      unit: '条',
      tone: pending > 0 ? 'warn' : 'neutral'
    },
    {
      label: 'P0/P1 告警',
      value: String(critical),
      unit: '条',
      tone: critical > 0 ? 'down' : 'neutral'
    },
    {
      label: '工单 SLA 超时',
      value: String(slaBreach),
      unit: '件',
      tone: slaBreach > 0 ? 'warn' : 'neutral'
    }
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

async function ack(row: Record<string, unknown>): Promise<void> {
  const alertNo = String(row['alert_no'] ?? '')
  const handler = window.prompt(`确认告警 ${alertNo}，填写处理人：`) ?? ''
  if (!handler) return
  actionError.value = ''
  saving.value = alertNo
  try {
    await ackAlert(alertNo, handler)
    await alerts.load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = ''
  }
}

onMounted(() => {
  if (canAlertRead) void alerts.load()
  if (canTicket) void tickets.load()
})
</script>

<template>
  <div class="panel">
    <PayStatStrip :items="stats" label="告警概览" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <section class="block">
      <header class="block__header">
        <h2 class="block__title">告警</h2>
        <label class="field">
          <span>级别</span>
          <select v-model="level" @change="alerts.load()">
            <option value="">全部</option>
            <option value="P0">P0</option>
            <option value="P1">P1</option>
            <option value="P2">P2</option>
          </select>
        </label>
      </header>

      <PayDataTable
        :columns="alertColumns"
        :rows="alerts.rows.value"
        row-key="alert_no"
        :state="canAlertRead ? alerts.status.value : 'forbidden'"
        :loading="alerts.status.value === 'loading'"
        :error-text="alerts.errorMessage.value"
        empty-text="当前没有告警；规则触发才产生记录"
        empty-art
        @retry="alerts.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'fired_at'">{{
            formatDateTime(record.fired_at as string | null)
          }}</span>
          <span v-else-if="column.key === 'acked_at'">
            {{ formatDateTime(record.acked_at as string | null) }}
          </span>
          <PayStatusTag
            v-else-if="column.key === 'level'"
            kind="notify"
            :code="String(record.level ?? '')"
          />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>

        <template #actions="{ record }">
          <button
            v-if="canAck && !record.acked_at"
            type="button"
            class="link-button"
            :disabled="saving === String(record.alert_no)"
            @click="ack(record)"
          >
            确认
          </button>
        </template>
      </PayDataTable>
    </section>

    <section v-if="canTicket" class="block">
      <header class="block__header">
        <h2 class="block__title">工单</h2>
        <span class="block__meta">首响与解决时限由 SLA 规则给出，超时会在 SLA 列标记</span>
      </header>
      <PayDataTable
        :columns="ticketColumns"
        :rows="tickets.rows.value"
        row-key="ticket_no"
        :state="tickets.status.value"
        :loading="tickets.status.value === 'loading'"
        :error-text="tickets.errorMessage.value"
        empty-text="没有工单"
        readonly
        @retry="tickets.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'first_resp_deadline'">
            {{ formatDateTime(record.first_resp_deadline as string | null) }}
          </span>
          <span v-else-if="column.key === 'sla_ok'">
            {{ record.sla_ok === 0 ? '超时' : record.sla_ok === 1 ? '达标' : '—' }}
          </span>
          <span v-else>{{ displayValue(record[column.key]) }}</span>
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

.block__meta {
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
