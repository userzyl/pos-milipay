<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatMoney } from '@pos-web/shared'
import {
  PayAmount,
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn,
  PayModal
} from '@pos-web/ui'
import {
  applyMerchantRefund,
  approveMerchantRefund,
  executeMerchantRefund,
  fetchMerchantRefundDetail,
  fetchMerchantRefunds,
  type MerchantRefundView
} from '@/api/refund'
import { session } from '@/stores/instance'

/**
 * P-MC-03 商户退款（mch.refund.read）。
 *
 * 列表接口不提供筛选/分页；发起、审核、执行分别按权限码开放，写操作均带幂等键。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('mch.refund.read')
const canDetail = auth.can('mch.refund.detail')
const canApply = auth.can('mch.refund.apply') && !readonly
const canApprove = auth.can('mch.refund.approve') && !readonly
const canExecute = auth.can('mch.refund.execute') && !readonly

const filters = reactive({ status: '', pay_no: '' })

const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<MerchantRefundView>(() =>
  fetchMerchantRefunds({
    status: filters.status || undefined,
    pay_no: filters.pay_no.trim() || undefined
  })
)

const page = ref(1)
const pageSize = ref(5)
const filteredRows = computed(() =>
  rows.value.filter(
    (row) =>
      (!filters.status || row.status === filters.status) &&
      (!filters.pay_no || row.pay_no.includes(filters.pay_no.trim()))
  )
)
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredRows.value.slice(start, start + pageSize.value)
})
function onFilter(): void {
  page.value = 1
}
function onPagerChange(next: number, size: number): void {
  pageSize.value = Math.min(10, Math.max(5, size || pageSize.value))
  page.value = next
}

const detail = ref<MerchantRefundView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showApply = ref(false)
const applying = ref(false)
const applyForm = reactive({
  pay_no: '',
  out_refund_no: '',
  amount: '',
  reason_code: ''
})

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'refund_no', title: '退款单号', dataIndex: 'refund_no', width: 190 },
  { key: 'out_refund_no', title: '外部退款单号', dataIndex: 'out_refund_no', width: 170 },
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 190 },
  { key: 'amount', title: '退款金额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'refundable_before', title: '原单可退', dataIndex: 'refundable_before', width: 120, align: 'right' },
  { key: 'refundable_after', title: '退款后可退', dataIndex: 'refundable_after', width: 130, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 190 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '退款单号', value: value.refund_no },
    { label: '支付单号', value: value.pay_no },
    { label: '金额', value: formatMoney({ amountFen: value.amount }) },
    { label: '退款前可退', value: formatMoney({ amountFen: value.refundable_before }) },
    { label: '退款后可退', value: formatMoney({ amountFen: value.refundable_after }) },
    { label: '状态', value: value.status },
    { label: '渠道退款单号', value: value.channel_refund_no || '—' }
  ]
})

function cellValue(record: Record<string, unknown>, key: unknown): string {
  const value = record[String(key ?? '')]
  return value === null || value === undefined || value === '' ? '—' : String(value)
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchMerchantRefundDetail(String(row['refund_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

function resetApplyForm(): void {
  applyForm.pay_no = ''
  applyForm.out_refund_no = ''
  applyForm.amount = ''
  applyForm.reason_code = ''
}

async function submitApply(): Promise<void> {
  const amount = Number(applyForm.amount)
  if (!applyForm.pay_no.trim() || !applyForm.out_refund_no.trim()) {
    actionError.value = '请填写支付单号与外部退款单号'
    return
  }
  if (!Number.isSafeInteger(amount) || amount <= 0) {
    actionError.value = '退款金额必须是大于 0 的整数分'
    return
  }
  applying.value = true
  actionError.value = ''
  try {
    await applyMerchantRefund(
      {
        pay_no: applyForm.pay_no.trim(),
        out_refund_no: applyForm.out_refund_no.trim(),
        amount,
        reason_code: applyForm.reason_code.trim() || undefined
      },
      createIdempotencyKey()
    )
    showApply.value = false
    resetApplyForm()
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    applying.value = false
  }
}

async function approve(row: Record<string, unknown>): Promise<void> {
  actionError.value = ''
  try {
    await approveMerchantRefund(String(row['refund_no'] ?? ''), createIdempotencyKey())
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

async function execute(row: Record<string, unknown>): Promise<void> {
  const refundNo = String(row['refund_no'] ?? '')
  if (!window.confirm(`确认执行退款 ${refundNo}？执行后将提交渠道。`)) return
  actionError.value = ''
  try {
    await executeMerchantRefund(refundNo, createIdempotencyKey())
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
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
        <h1 class="page__title">退款</h1>
        <p class="page__hint">发起、审核、执行分别受权限码控制；执行前需二次确认。</p>
      </div>
      <button v-if="canApply" type="button" class="primary-button" @click="showApply = !showApply">
        {{ showApply ? '收起退款申请' : '发起退款' }}
      </button>
    </header>

    <PayModal
      :open="showApply"
      title="发起退款"
      width="md"
      @close="showApply = false"
    >
      <form class="apply-form" @submit.prevent="submitApply">
      <label class="field">
        <span>支付单号</span>
        <input v-model="applyForm.pay_no" placeholder="pay_no" />
      </label>
      <label class="field">
        <span>外部退款单号</span>
        <input v-model="applyForm.out_refund_no" placeholder="out_refund_no" />
      </label>
      <label class="field">
        <span>退款金额（分）</span>
        <input v-model="applyForm.amount" inputmode="numeric" placeholder="整数分" />
      </label>
      <label class="field">
        <span>原因码</span>
        <input v-model="applyForm.reason_code" placeholder="可选" />
      </label>
      <button type="submit" class="primary-button" :disabled="applying">
        {{ applying ? '提交中' : '提交申请' }}
      </button>
    </form>
    </PayModal>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <div class="filter-bar">
      <label class="field">
        <span>支付单号</span>
        <input v-model="filters.pay_no" placeholder="按支付单号筛选" @input="onFilter" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status" @change="onFilter">
          <option value="">全部</option>
          <option value="APPLIED">已申请</option>
          <option value="APPROVING">审核中</option>
          <option value="PROCESSING">退款中</option>
          <option value="SUCCESS">成功</option>
          <option value="FAILED">失败</option>
        </select>
      </label>
    </div>

    <PayDetailPanel
      v-if="detail"
      title="退款详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="pagedRows"
      row-key="refund_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无退款单"
      :total="filteredRows.length"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="onPagerChange"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount
          v-if="
            column.key === 'amount' ||
            column.key === 'refundable_before' ||
            column.key === 'refundable_after'
          "
          :amount-fen="Number(record[String(column.key)] ?? 0)"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="refund"
          :code="String(record.status ?? '')"
        />
        <span v-else>{{ cellValue(record, column.key) }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button
          v-if="canApprove && record.status === 'APPLIED'"
          type="button"
          class="link-button"
          @click="approve(record)"
        >
          审核
        </button>
        <button
          v-if="canExecute && record.status === 'APPROVING'"
          type="button"
          class="link-button is-danger"
          @click="execute(record)"
        >
          执行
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

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  margin-bottom: 12px;
}

.apply-form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.field input {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.link-button.is-danger {
  color: var(--pay-color-danger);
}
</style>
