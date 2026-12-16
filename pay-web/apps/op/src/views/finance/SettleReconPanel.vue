<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, formatMoney, displayValue } from '@pos-web/shared'
import {
  DictText,
  PayAmount,
  PayDataTable,
  PayModal,
  PayStatStrip,
  PayStatusTag,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  autoCloseReconDiffs,
  fetchReconDiffs,
  handleReconDiff,
  type ReconDiff
} from '@/api/settle'
import { session } from '@/stores/instance'
import ReconBatchPanel from './recon/ReconBatchPanel.vue'

/** 差异池（11.2 差异八类、11.3 处置五动作、11.4 24 小时自动终态）。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('finance.recon.diffread')
const canAutoClose = auth.can('finance.recon.autoclose') && !readonly
const canHandle = auth.can('finance.recon.write') && !readonly
/**
 * §11.3 处置权限三档：财务全量（含销账/调账）、运营仅补单/转工单/忽略、
 * 服务商与商户只能查看与申诉。前端按调账权限区分全量/受限动作，后端仍以权限码为准。
 */
const canFullDispose = auth.can('finance.adjust.create')
const disposeActions = computed(() =>
  canFullDispose
    ? [
        { value: 'SUPPLEMENT', label: '补单' },
        { value: 'HOLD', label: '挂起' },
        { value: 'WRITE_OFF', label: '核销' },
        { value: 'IGNORE', label: '忽略' },
        { value: 'TRANSFER_MANUAL', label: '转人工' }
      ]
    : [
        { value: 'SUPPLEMENT', label: '补单（运营）' },
        { value: 'IGNORE', label: '忽略（运营）' },
        { value: 'TRANSFER_MANUAL', label: '转工单（运营）' }
      ]
)

const filters = reactive({ status: '' })
const { rows, status, errorMessage, load } = useList<ReconDiff>(() =>
  fetchReconDiffs({ status: filters.status || undefined })
)
const actionError = ref('')
const actionHint = ref('')
const saving = ref(false)
const showForm = ref(false)
const handleDraft = reactive({
  diff_no: '',
  action: 'SUPPLEMENT',
  reason_code: '',
  evidence_ref: '',
  reviewer: '',
  amount_fen: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'diff_no', title: '差异号', dataIndex: 'diff_no', width: 150 },
  { key: 'diff_type', title: '类型', dataIndex: 'diff_type', width: 140 },
  { key: 'pool_type', title: '池', dataIndex: 'pool_type', width: 90 },
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 160 },
  { key: 'delta', title: '差额', dataIndex: 'delta', width: 110, align: 'right' },
  { key: 'owner', title: '归属方', dataIndex: 'owner', width: 90 },
  { key: 'deadline_at', title: '终态截止', dataIndex: 'deadline_at', width: 160 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'handler', title: '处理人', dataIndex: 'handler', width: 100 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const open = all.filter((row) => !row.closed_at).length
  const autoIgnored = all.filter((row) => row.auto_ignored === 1).length
  const delta = all.reduce((sum, row) => sum + Math.abs(row.delta ?? 0), 0)
  return [
    { label: '未结差异', value: String(open), unit: '笔', tone: open > 0 ? 'warn' : 'neutral' },
    { label: '金额绝对值合计', value: formatMoney({ amountFen: delta }) },
    {
      label: '自动忽略',
      value: String(autoIgnored),
      unit: '笔',
      hint: '超过 24 小时按既定口径自动忽略，需可追溯'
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

async function autoClose(): Promise<void> {
  if (!window.confirm('对超过 24 小时的差异执行自动终态？该动作会写入审计。')) return
  actionError.value = ''
  saving.value = true
  try {
    await autoCloseReconDiffs(createIdempotencyKey())
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function submitHandle(): Promise<void> {
  if (!handleDraft.diff_no) {
    actionError.value = '差异号必填'
    return
  }
  actionError.value = ''
  actionHint.value = ''
  saving.value = true
  try {
    await handleReconDiff(
      {
        diff_no: handleDraft.diff_no,
        action: handleDraft.action,
        reason_code: handleDraft.reason_code || undefined,
        evidence_ref: handleDraft.evidence_ref || undefined,
        reviewer: handleDraft.reviewer || undefined,
        amount_fen: handleDraft.amount_fen ? Number(handleDraft.amount_fen) : undefined
      },
      createIdempotencyKey()
    )
    actionHint.value = `差异 ${handleDraft.diff_no} 已按 ${handleDraft.action} 处置`
      showForm.value = false
    handleDraft.diff_no = ''
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <div class="panel">
    <ReconBatchPanel v-if="canRead" />

    <PayStatStrip :items="stats" label="差异池概览" />

    <div class="panel__bar">
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status" @change="load">
          <option value="">全部</option>
          <option value="OPEN">待处理</option>
          <option value="HANDLING">处理中</option>
          <option value="CLOSED">已结案</option>
        </select>
      </label>
      <button
        v-if="canAutoClose"
        type="button"
        class="button is-ghost"
        :disabled="saving"
        @click="autoClose"
      >
        自动终态
      </button>
      <button v-if="canHandle" type="button" class="button" @click="showForm = true">提交处置</button>
    </div>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionHint" class="page__hint">{{ actionHint }}</p>

    <PayModal
      :open="showForm && canHandle"
      title="提交差异处置"
      width="md"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="submitHandle">
      <label class="field">
        <span>差异号</span>
        <input v-model="handleDraft.diff_no" required />
      </label>
      <label class="field">
        <span>处置动作</span>
        <select v-model="handleDraft.action">
          <option v-for="action in disposeActions" :key="action.value" :value="action.value">
            {{ action.label }}
          </option>
        </select>
      </label>
      <label class="field">
        <span>原因码</span>
        <input v-model="handleDraft.reason_code" />
      </label>
      <label class="field">
        <span>证据引用</span>
        <input v-model="handleDraft.evidence_ref" />
      </label>
      <label class="field">
        <span>复核人</span>
        <input v-model="handleDraft.reviewer" placeholder="≥1000 元核销必填" />
      </label>
      <label class="field">
        <span>金额（分）</span>
        <input v-model="handleDraft.amount_fen" type="number" min="0" />
      </label>
      <button type="submit" class="button" :disabled="saving">提交处置</button>
    </form>
    </PayModal>

    <p class="panel__note">
      处置权限三档：财务全量（含销账/调账）、运营仅补单/转工单/忽略、服务商与商户只能查看与申诉；
      动作由后端按差异类型与权限裁剪。
    </p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="diff_no"
      :state="canRead ? status : 'forbidden'"
      :loading="status === 'loading'"
      :error-text="errorMessage"
      empty-text="当前条件下没有差异；差异按八类口径归池，不在这里就等于对平"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'delta'" :amount-fen="Number(record.delta ?? 0)" />
        <span v-else-if="column.key === 'deadline_at'">
          {{ formatDateTime(record.deadline_at as string | null) }}
        </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="reconDiff"
          :code="String(record.status ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'diff_type'"
          dict="reconDiffType"
          :code="String(record['diff_type'] ?? '')"
        />
        <DictText
          v-else-if="column.key === 'pool_type'"
          kind="abnormalPoolType"
          :code="record['pool_type'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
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

.button.is-ghost {
  color: var(--ink-2);
  background: var(--bg);
  border-color: var(--border-strong);
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
</style>
