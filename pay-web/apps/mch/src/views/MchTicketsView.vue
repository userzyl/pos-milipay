<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import {
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  type PayDetailItem,
  PayModal
} from '@pos-web/ui'
import {
  createMchTicket,
  fetchMchTicketDetail,
  fetchMchTickets,
  replyMchTicket,
  type MchTicket
} from '@/api/mch'
import { session } from '@/stores/instance'
import TicketCreateForm from './TicketCreateForm.vue'
import { mchTicketColumns } from './mch-ticket-columns'
import TicketReplyForm from './TicketReplyForm.vue'

/** P-MC-11 公告与帮助（mch.ticket.read）；列表/详情/新建/回复。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('mch.ticket.read')
const canDetail = auth.can('mch.ticket.detail')
const canCreate = auth.can('mch.ticket.create') && !readonly
const canReply = auth.can('mch.ticket.reply') && !readonly

const status = ref('')
const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<MchTicket>(() => fetchMchTickets(status.value || undefined))
const detail = ref<MchTicket | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showCreate = ref(false)
const replyOpen = ref(false)
const saving = ref(false)

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '工单号', value: value.ticket_no },
    { label: '类型', value: value.ticket_type },
    { label: '优先级', value: value.priority },
    { label: '主题', value: value.subject },
    { label: '状态', value: value.status },
    { label: '来源', value: value.source },
    { label: '处理人', value: value.assignee || '—' },
    { label: '首响时间', value: formatDateTime(value.first_resp_at) },
    { label: '首响时限', value: formatDateTime(value.first_resp_deadline) },
    { label: '解决时间', value: formatDateTime(value.resolved_at) }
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

function onSearch(): void {
  void load()
}

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchMchTicketDetail(String(row['ticket_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function create(payload: {
  ticket_type: string
  priority: string
  subject: string
}): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await createMchTicket(payload, createIdempotencyKey())
    showCreate.value = false
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

function openReply(row: Record<string, unknown>): void {
  detail.value = row as unknown as MchTicket
  replyOpen.value = true
  actionError.value = ''
}

async function reply(content: string): Promise<void> {
  const ticketNo = detail.value?.ticket_no
  if (!ticketNo || !content.trim()) {
    actionError.value = '回复内容必填'
    return
  }
  saving.value = true
  actionError.value = ''
  try {
    await replyMchTicket({ ticket_no: ticketNo, content: content.trim() }, createIdempotencyKey())
    replyOpen.value = false
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">工单</h1>
        <p class="page__hint">只读写本商户工单；新建与回复受权限码控制。</p>
      </div>
      <button
        v-if="canCreate"
        type="button"
        class="primary-button"
        @click="showCreate = !showCreate"
      >
        {{ showCreate ? '收起' : '新建工单' }}
      </button>
    </header>

    <PayModal
      :open="showCreate"
      title="新建工单"
      width="md"
      @close="showCreate = false"
    >
      <TicketCreateForm
        :saving="saving"
        @submit="create"
        @cancel="showCreate = false"
      />
    </PayModal>

    <div class="filters">
      <label class="field">
        <span>状态</span>
        <select v-model="status" @change="onSearch">
          <option value="">全部</option>
          <option value="OPEN">待受理</option>
          <option value="HANDLING">处理中</option>
          <option value="WAITING">待补充</option>
          <option value="RESOLVED">已解决</option>
          <option value="CLOSED">已关闭</option>
        </select>
      </label>
    </div>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="工单详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayModal
      :open="replyOpen && detail !== null && canReply"
      title="回复工单"
      width="md"
      @close="replyOpen = false"
    >
      <TicketReplyForm
        v-if="detail && canReply"
        :ticket-no="detail.ticket_no"
        :saving="saving"
        @submit="reply"
        @cancel="replyOpen = false"
      />
    </PayModal>

    <PayDataTable
      :columns="mchTicketColumns"
      :rows="rows"
      row-key="ticket_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无工单"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="ticket"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'first_resp_deadline'">
          {{ formatDateTime(String(record.first_resp_deadline ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canReply" type="button" class="link-button" @click="openReply(record)">
          回复
        </button>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.primary-button {
  padding: 6px 16px;
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.create-form,
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.field input,
.field select {
  padding: 6px 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
