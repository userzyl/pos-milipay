<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, createRequestId, formatDateTime, formatMoney } from '@pos-web/shared'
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
  applyPartnerInvoice,
  fetchPartnerInvoiceDetail,
  fetchPartnerInvoices,
  type PartnerInvoice
} from '@/api/partner'
import { session } from '@/stores/instance'

/** P-SP-08 发票（sp.invoice.read）；列表/详情/申请；下载缺口隐藏。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('sp.invoice.read')
const canDetail = auth.can('sp.invoice.detail')
const canApply = auth.can('sp.invoice.apply') && !readonly

const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<PartnerInvoice>(fetchPartnerInvoices)
const detail = ref<PartnerInvoice | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showApply = ref(false)
const saving = ref(false)
const form = reactive({
  scope: '',
  period: '',
  amount: '',
  tax_rate_bp: '',
  buyer_name: ''
})

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'invoice_no', title: '发票号', dataIndex: 'invoice_no', width: 170 },
  { key: 'invoice_type', title: '类型', dataIndex: 'invoice_type', width: 90 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 100 },
  { key: 'amount', title: '金额', dataIndex: 'amount', width: 120, align: 'right' },
  { key: 'tax_amount', title: '税额', dataIndex: 'tax_amount', width: 110, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'requested_at', title: '申请时间', dataIndex: 'requested_at', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '发票号', value: value.invoice_no },
    { label: '类型', value: value.invoice_type },
    { label: '范围', value: value.scope || '—' },
    { label: '账期', value: value.period },
    { label: '金额', value: formatMoney({ amountFen: value.amount }) },
    { label: '税率(bp)', value: String(value.tax_rate_bp) },
    { label: '税额', value: formatMoney({ amountFen: value.tax_amount }) },
    { label: '购方名称', value: value.buyer_name },
    { label: '状态', value: value.status },
    { label: '申请时间', value: formatDateTime(value.requested_at) },
    { label: '开具时间', value: formatDateTime(value.issued_at) },
    { label: '交付时间', value: formatDateTime(value.delivered_at) }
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

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchPartnerInvoiceDetail(String(row['invoice_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function apply(): Promise<void> {
  const amount = Number(form.amount)
  const taxRate = Number(form.tax_rate_bp)
  if (!form.period.trim() || !form.buyer_name.trim()) {
    actionError.value = '账期与购方名称必填'
    return
  }
  if (!Number.isSafeInteger(amount) || amount <= 0 || !Number.isSafeInteger(taxRate)) {
    actionError.value = '金额必须是正整数分，税率为整数 bp'
    return
  }
  saving.value = true
  actionError.value = ''
  try {
    await applyPartnerInvoice(
      {
        scope: form.scope.trim(),
        period: form.period.trim(),
        amount,
        tax_rate_bp: taxRate,
        buyer_name: form.buyer_name.trim(),
        request_no: createRequestId()
      },
      createIdempotencyKey()
    )
    showApply.value = false
    form.scope = ''
    form.period = ''
    form.amount = ''
    form.tax_rate_bp = ''
    form.buyer_name = ''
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
        <h1 class="page__title">发票</h1>
        <p class="page__hint">本服务商发票查询与开票申请。</p>
      </div>
      <button v-if="canApply" type="button" class="primary-button" @click="showApply = !showApply">
        {{ showApply ? '收起申请' : '申请发票' }}
      </button>
    </header>

    <PayModal
      :open="showApply"
      title="申请发票"
      width="md"
      @close="showApply = false"
    >
      <form class="apply-form" @submit.prevent="apply">
      <label class="field"
        ><span>范围</span><input v-model="form.scope" placeholder="可选"
      /></label>
      <label class="field"
        ><span>账期</span><input v-model="form.period" placeholder="YYYY-MM"
      /></label>
      <label class="field"
        ><span>金额（分）</span><input v-model="form.amount" inputmode="numeric"
      /></label>
      <label class="field"
        ><span>税率(bp)</span><input v-model="form.tax_rate_bp" inputmode="numeric"
      /></label>
      <label class="field"><span>购方名称</span><input v-model="form.buyer_name" /></label>
      <button type="submit" class="primary-button" :disabled="saving">提交申请</button>
    </form>
    </PayModal>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="发票详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="invoice_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无发票"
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
        <span v-else-if="column.key === 'requested_at'">
          {{ formatDateTime(String(record.requested_at ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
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

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
