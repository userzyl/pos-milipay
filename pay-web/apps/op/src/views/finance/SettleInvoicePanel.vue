<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {PayAmount,
  PayDataTable,
  PayStatStrip,
  PayStatusTag,
  type PayStatItem,
  type PayTableColumn
  } from '@pos-web/ui'
import { fetchInvoices, issueInvoice, postLedgerAdjust, type InvoiceRecord } from '@/api/settle'
import { session } from '@/stores/instance'

/** 发票与调账（11.5 调账、冲正与发票）：两者都改账，所以放在同一页签里复核。 */
const auth = session().auth
const readonly = auth.readonly === true
const canInvoiceRead = auth.can('finance.invoice.read')
const canInvoiceWrite = auth.can('finance.invoice.write') && !readonly
const canAdjust = auth.can('finance.adjust.create') && !readonly

const filters = reactive({ tenant_id: '' })
const { rows, status, errorMessage, load } = useList<InvoiceRecord>(() =>
  fetchInvoices({ tenant_id: filters.tenant_id || undefined })
)
const actionError = ref('')
const saving = ref(false)

const invoiceDraft = reactive({
  tenant_id: '',
  invoice_no: '',
  invoice_type: 'NORMAL',
  scope: '',
  period: '',
  amount: '',
  tax_rate_bp: '',
  buyer_name: ''
})
const adjustDraft = reactive({
  tenant_id: '',
  adjust_no: '',
  debit_account_no: '',
  debit_account_code: '',
  credit_account_no: '',
  credit_account_code: '',
  amount: '',
  reason_code: '',
  reviewer: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'invoice_no', title: '发票号', dataIndex: 'invoice_no', width: 150 },
  { key: 'invoice_type', title: '类型', dataIndex: 'invoice_type', width: 100 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 100 },
  { key: 'amount', title: '金额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'tax_amount', title: '税额', dataIndex: 'tax_amount', width: 110, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'issued_at', title: '开具时间', dataIndex: 'issued_at', width: 160 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const issued = all.filter((row) => Boolean(row.issued_at)).length
  const unissued = all.length - issued
  return [
    { label: '发票记录', value: String(all.length), unit: '张', hint: '当前筛选条件下的发票记录' },
    { label: '已开具', value: String(issued), unit: '张', tone: issued > 0 ? 'up' : 'neutral' },
    { label: '未开具', value: String(unissued), unit: '张', tone: unissued > 0 ? 'warn' : 'neutral' }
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

async function submitInvoice(): Promise<void> {
  if (!invoiceDraft.tenant_id || !invoiceDraft.invoice_no || !invoiceDraft.amount) {
    actionError.value = '租户、发票号与金额都必须填写'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await issueInvoice(
      {
        tenant_id: invoiceDraft.tenant_id,
        invoice_no: invoiceDraft.invoice_no,
        invoice_type: invoiceDraft.invoice_type,
        scope: invoiceDraft.scope,
        period: invoiceDraft.period,
        amount: Number(invoiceDraft.amount),
        tax_rate_bp: Number(invoiceDraft.tax_rate_bp || 0),
        buyer_name: invoiceDraft.buyer_name
      },
      createIdempotencyKey()
    )
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function submitAdjust(): Promise<void> {
  if (!adjustDraft.tenant_id || !adjustDraft.reason_code || !adjustDraft.reviewer) {
    actionError.value = '调账必须给原因码与复核人，否则不能入账'
    return
  }
  if (
    !adjustDraft.debit_account_no ||
    !adjustDraft.credit_account_no ||
    !adjustDraft.debit_account_code ||
    !adjustDraft.credit_account_code
  ) {
    actionError.value = '借贷双方账户与科目代码都必须填写：科目决定借贷方向，缺了无法校验平衡'
    return
  }
  if (!adjustDraft.debit_account_code || !adjustDraft.credit_account_code) {
    actionError.value = '调账需要一借一贷两个账户'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await postLedgerAdjust(
      {
        tenant_id: adjustDraft.tenant_id,
        adjust_no: adjustDraft.adjust_no,
        reason_code: adjustDraft.reason_code,
        reviewer: adjustDraft.reviewer,
        legs: [
          {
            account_no: adjustDraft.debit_account_no,
            account_code: adjustDraft.debit_account_code,
            // 后端只认 IN / OUT；DEBIT 与 CREDIT 会被直接拒。
            direction: 'OUT',
            amount_fen: Math.round(Number(adjustDraft.amount || 0) * 100)
          },
          {
            account_no: adjustDraft.credit_account_no,
            account_code: adjustDraft.credit_account_code,
            direction: 'IN',
            amount_fen: Math.round(Number(adjustDraft.amount || 0) * 100)
          }
        ]
      },
      createIdempotencyKey()
    )
    adjustDraft.adjust_no = ''
    actionError.value = '调账已提交，等待复核人确认'
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  if (canInvoiceRead) void load()
})
</script>

<template>
  <div class="panel">
    <PayStatStrip :items="stats" label="发票概览" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <section class="block">
      <h3 class="block__title">发票</h3>
      <PayDataTable
        :columns="columns"
        :rows="rows"
        row-key="invoice_no"
        :state="canInvoiceRead ? status : 'forbidden'"
        :loading="status === 'loading'"
        :error-text="errorMessage"
        empty-text="没有发票记录；开票前先确认账期与金额一致"
        empty-art
        @retry="load"
      >
        <template #bodyCell="{ column, record }">
          <PayAmount
            v-if="column.key === 'amount' || column.key === 'tax_amount'"
            :amount-fen="Number(record[column.key] ?? 0)"
          />
          <PayStatusTag
            v-else-if="column.key === 'status'"
            kind="invoice"
            :code="String(record.status ?? '')"
          />
          <span v-else-if="column.key === 'issued_at'">
            {{ formatDateTime(record.issued_at as string | null) }}
          </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
      </PayDataTable>

      <div v-if="canInvoiceWrite" class="form-grid">
        <label class="field"><span>租户</span><input v-model="invoiceDraft.tenant_id" /></label>
        <label class="field"><span>发票号</span><input v-model="invoiceDraft.invoice_no" /></label>
        <label class="field">
          <span>类型</span>
          <select v-model="invoiceDraft.invoice_type">
            <option value="NORMAL">蓝票</option>
            <option value="RED">红票</option>
          </select>
        </label>
        <label class="field"
          ><span>范围</span><input v-model="invoiceDraft.scope" placeholder="如 SETTLE"
        /></label>
        <label class="field"
          ><span>账期</span><input v-model="invoiceDraft.period" placeholder="如 2026-11"
        /></label>
        <label class="field"
          ><span>金额（分）</span><input v-model="invoiceDraft.amount" inputmode="numeric"
        /></label>
        <label class="field"
          ><span>税率（BP）</span><input v-model="invoiceDraft.tax_rate_bp" inputmode="numeric"
        /></label>
        <label class="field"><span>抬头</span><input v-model="invoiceDraft.buyer_name" /></label>
        <button type="button" class="button" :disabled="saving" @click="submitInvoice">
          开具发票
        </button>
      </div>
    </section>

    <section v-if="canAdjust" class="block">
      <h3 class="block__title">调账</h3>
      <p class="block__note">
        调账是一借一贷的成对分录：金额必须相等，原因码与复核人都要落库，事后方能回答"为什么改这一笔"。
      </p>
      <div class="form-grid">
        <label class="field"><span>租户</span><input v-model="adjustDraft.tenant_id" /></label>
        <label class="field"><span>调账单号</span><input v-model="adjustDraft.adjust_no" /></label>
        <label class="field"
          ><span>借方账户</span><input v-model="adjustDraft.debit_account_no"
        /></label>
        <label class="field"
          ><span>借方科目代码</span><input
            v-model="adjustDraft.debit_account_code"
            placeholder="如 2202 应付账款"
        /></label>
        <label class="field"
          ><span>贷方账户</span><input v-model="adjustDraft.credit_account_no"
        /></label>
        <label class="field"
          ><span>贷方科目代码</span><input
            v-model="adjustDraft.credit_account_code"
            placeholder="如 1002 银行存款"
        /></label>
        <label class="field"
          ><span>金额（元）</span><input v-model="adjustDraft.amount" inputmode="decimal"
        /></label>
        <small class="field-hint">金额按元录入，内部转为整数分提交，避免小数误差</small>
        <label class="field"><span>原因码</span><input v-model="adjustDraft.reason_code" /></label>
        <label class="field"><span>复核人</span><input v-model="adjustDraft.reviewer" /></label>
        <button type="button" class="button" :disabled="saving" @click="submitAdjust">
          提交调账
        </button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.block {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.block__title {
  margin: 0;
  color: var(--ink-2);
  font-weight: 600;
  font-size: var(--text-label);
  letter-spacing: 0.04em;
}

.block__note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.button {
  align-self: end;
  height: 32px;
  padding: 0 14px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: 12px;
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
</style>
