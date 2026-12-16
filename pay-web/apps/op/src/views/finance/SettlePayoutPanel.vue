<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatMoney, displayValue } from '@pos-web/shared'
import {
  PayAmount,
  PayDataTable,
  PayStatStrip,
  PayStatusTag,
  type PayStatItem,
  type PayTableColumn,
  PayModal
} from '@pos-web/ui'
import {
  createPayout,
  fetchPayouts,
  markPayoutFailed,
  markPayoutPaid,
  reviewPayout,
  submitPayout,
  type PayoutOrder
} from '@/api/settle'
import { session } from '@/stores/instance'

/** 划付（10.4 §提现与保证金、10.7 划付回单对账）：四段推进，每段都留双人痕迹。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('finance.payout.read')
const canCreate = auth.can('finance.payout.create') && !readonly
const canSubmit = auth.can('finance.payout.submit') && !readonly
const canReview = auth.can('finance.payout.review') && !readonly
const canPaid = auth.can('finance.payout.paid') && !readonly
const canFail = auth.can('finance.payout.fail') && !readonly

const filters = reactive({ tenant_id: '' })
const { rows, status, errorMessage, load } = useList<PayoutOrder>(() =>
  fetchPayouts({ tenant_id: filters.tenant_id || undefined })
)
const actionError = ref('')
const saving = ref(false)
const showForm = ref(false)
const draft = reactive({
  tenant_id: '',
  settle_no: '',
  amount: '',
  payee_account_no: '',
  mch_no: '',
  account_no: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'payout_no', title: '划付单号', dataIndex: 'payout_no', width: 160 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'settle_no', title: '关联结算单', dataIndex: 'settle_no', width: 160 },
  { key: 'amount', title: '金额', dataIndex: 'amount', width: 130, align: 'right' },
  { key: 'reviewer1', title: '复核一', dataIndex: 'reviewer1', width: 100 },
  { key: 'reviewer2', title: '复核二', dataIndex: 'reviewer2', width: 100 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 190 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const pending = all.filter((row) => row.status === 'CREATED' || row.status === 'SUBMITTED').length
  const review = all.filter((row) => row.status === 'REVIEWED').length
  const inTransit = all
    .filter((row) => row.status !== 'PAID' && row.status !== 'FAILED')
    .reduce((sum, row) => sum + row.amount, 0)
  return [
    {
      label: '在途划付',
      value: formatMoney({ amountFen: inTransit }),
      hint: '尚未打款成功或已失败的金额合计'
    },
    { label: '待推进', value: String(pending), unit: '笔' },
    { label: '待出款', value: String(review), unit: '笔', tone: review > 0 ? 'warn' : 'neutral' }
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

async function run(action: () => Promise<void>): Promise<void> {
  actionError.value = ''
  saving.value = true
  try {
    await action()
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

function submitCreate(): void {
  if (!draft.tenant_id || !draft.settle_no || !draft.amount) {
    actionError.value = '租户、结算单与金额都必须填写'
    return
  }
  void run(async () => {
    await createPayout(
      {
        tenant_id: draft.tenant_id,
        settle_no: draft.settle_no,
        amount: Number(draft.amount),
        payee_account_no: draft.payee_account_no,
        mch_no: draft.mch_no || undefined,
        account_no: draft.account_no || undefined
      },
      createIdempotencyKey()
    )
    showForm.value = false
  })
}

function doSubmit(row: Record<string, unknown>): void {
  const tenantId = String(row['tenant_id'] ?? '')
  const payoutNo = String(row['payout_no'] ?? '')
  if (!window.confirm(`提交划付 ${payoutNo} 进入复核？`)) return
  void run(() => submitPayout(tenantId, payoutNo, createIdempotencyKey()))
}

function doReview(row: Record<string, unknown>): void {
  const tenantId = String(row['tenant_id'] ?? '')
  const payoutNo = String(row['payout_no'] ?? '')
  const reviewer2 = window.prompt(`划付 ${payoutNo} 的第二复核人（不能与第一复核人相同）：`)
  if (!reviewer2) return
  void run(() => reviewPayout(tenantId, payoutNo, reviewer2, createIdempotencyKey()))
}

function doPaid(row: Record<string, unknown>): void {
  const tenantId = String(row['tenant_id'] ?? '')
  const payoutNo = String(row['payout_no'] ?? '')
  if (!window.confirm(`确认 ${payoutNo} 已出款？`)) return
  void run(() => markPayoutPaid(tenantId, payoutNo, createIdempotencyKey()))
}

function doFail(row: Record<string, unknown>): void {
  const tenantId = String(row['tenant_id'] ?? '')
  const payoutNo = String(row['payout_no'] ?? '')
  if (!window.confirm(`登记 ${payoutNo} 出款失败？失败原因由渠道回单决定。`)) return
  void run(() => markPayoutFailed(tenantId, payoutNo, createIdempotencyKey()))
}

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <div class="panel">
    <PayStatStrip :items="stats" label="划付概览" />

    <div class="panel__bar">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="可选" @keyup.enter="load" />
      </label>
      <button v-if="canCreate" type="button" class="button" @click="showForm = !showForm">
        {{ showForm ? '收起' : '新建划付' }}
      </button>
    </div>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayModal
      :open="showForm && canCreate"
      title="新建划付单"
      width="md"
      @close="showForm = false"
    >
      <div class="form-grid">
      <label class="field"><span>租户 ID</span><input v-model="draft.tenant_id" /></label>
      <label class="field"><span>结算单号</span><input v-model="draft.settle_no" /></label>
      <label class="field"
        ><span>金额（分）</span><input v-model="draft.amount" inputmode="numeric"
      /></label>
      <label class="field"><span>收款账号</span><input v-model="draft.payee_account_no" /></label>
      <label class="field"
        ><span>商户号</span><input v-model="draft.mch_no" placeholder="选填"
      /></label>
      <label class="field"
        ><span>账户号</span><input v-model="draft.account_no" placeholder="选填"
      /></label>
      <button type="button" class="button" :disabled="saving" @click="submitCreate">
        创建划付单
      </button>
    </div>

    </PayModal>

    <p class="panel__note">
      受理时间与出款时间由渠道回单回填；页面上的时间取自接口返回值，不在前端计算。
    </p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="payout_no"
      :state="canRead ? status : 'forbidden'"
      :loading="status === 'loading'"
      :error-text="errorMessage"
      empty-text="没有划付单；结算确认后可在此发起划付"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'amount'" :amount-fen="Number(record.amount ?? 0)" />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="payout"
          :code="String(record.status ?? '')"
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
          v-if="canSubmit && record.status === 'CREATED'"
          type="button"
          class="link-button"
          :disabled="saving"
          @click="doSubmit(record)"
        >
          提交
        </button>
        <button
          v-if="canReview && record.status === 'SUBMITTED'"
          type="button"
          class="link-button"
          :disabled="saving"
          @click="doReview(record)"
        >
          复核
        </button>
        <button
          v-if="canPaid && record.status === 'REVIEWED'"
          type="button"
          class="link-button"
          :disabled="saving"
          @click="doPaid(record)"
        >
          已出款
        </button>
        <button
          v-if="canFail && record.status !== 'PAID' && record.status !== 'FAILED'"
          type="button"
          class="link-button"
          :disabled="saving"
          @click="doFail(record)"
        >
          失败
        </button>
      </template>
    </PayDataTable>

    
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel__bar {
  display: flex;
  gap: 12px;
  align-items: end;
  flex-wrap: wrap;
}

.panel__note {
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
