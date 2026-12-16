<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {DictText, PayDataTable, type PayTableColumn, PayStatusTag   } from '@pos-web/ui'
import {
  createRiskDisposition,
  fetchAmlReports,
  fetchRiskDispositions,
  submitAmlReport,
  type AmlReport,
  type RiskDisposition
} from '@/api/risk'
import { session } from '@/stores/instance'
import RiskJudicialPanel from './RiskJudicialPanel.vue'

/** 处置 / AML 报送 / 司法协查（12 §12.4–12.5）。三块共用"提交后回到列表"的节奏。 */
const auth = session().auth
const readonly = auth.readonly === true
const canDispositionRead = auth.can('risk.disposition.read')
const canDispositionWrite = auth.can('risk.disposition.write') && !readonly
const canAmlRead = auth.can('risk.aml.read')
const canAmlWrite = auth.can('risk.aml.write') && !readonly
const canJudicialRead = auth.can('risk.judicial.read')
const canJudicialExecute = auth.can('risk.judicial.execute') && !readonly

const dispositions = useList<RiskDisposition>(() => fetchRiskDispositions({}))
const amlReports = useList<AmlReport>(() => fetchAmlReports({}))
const saving = ref(false)
const actionError = ref('')

const dispositionDraft = reactive({
  tenant_id: '',
  mch_no: '',
  operator: '',
  reason: '',
  deadline: '',
  scope: '',
  scope_value: ''
})
const amlDraft = reactive({
  report_no: '',
  tenant_id: '',
  mch_no: '',
  report_type: 'SUSPICIOUS',
  amount_fen: '',
  tx_refs: '',
  receiver: ''
})

const dispositionColumns: readonly PayTableColumn[] = [
  { key: 'disposition_no', title: '处置号', dataIndex: 'disposition_no', width: 150 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'mch_no', title: '商户', dataIndex: 'mch_no', width: 120 },
  { key: 'scope', title: '范围', dataIndex: 'scope', width: 100 },
  { key: 'reason', title: '原因', dataIndex: 'reason', width: 180 },
  { key: 'deadline', title: '到期', dataIndex: 'deadline', width: 160 },
  { key: 'operator', title: '处置人', dataIndex: 'operator', width: 110 }
]

const amlColumns: readonly PayTableColumn[] = [
  { key: 'report_no', title: '报送号', dataIndex: 'report_no', width: 150 },
  { key: 'report_type', title: '类型', dataIndex: 'report_type', width: 120 },
  { key: 'mch_no', title: '商户', dataIndex: 'mch_no', width: 120 },
  { key: 'amount_fen', title: '金额（分）', dataIndex: 'amount_fen', width: 120, align: 'right' },
  { key: 'receiver', title: '接收方', dataIndex: 'receiver', width: 140 },
  { key: 'submitted_at', title: '报送时间', dataIndex: 'submitted_at', width: 160 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 }
]

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function submitDisposition(): Promise<void> {
  if (!dispositionDraft.tenant_id || !dispositionDraft.reason) {
    actionError.value = '租户与原因都必须填写'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await createRiskDisposition({ ...dispositionDraft }, createIdempotencyKey())
    dispositionDraft.reason = ''
    await dispositions.load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function submitAml(): Promise<void> {
  if (!amlDraft.report_no || !amlDraft.mch_no) {
    actionError.value = '报送号与商户都必须填写'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await submitAmlReport(
      {
        report_no: amlDraft.report_no,
        tenant_id: amlDraft.tenant_id,
        mch_no: amlDraft.mch_no,
        report_type: amlDraft.report_type,
        amount_fen: Number(amlDraft.amount_fen || 0),
        tx_refs: amlDraft.tx_refs,
        receiver: amlDraft.receiver
      },
      createIdempotencyKey()
    )
    amlDraft.report_no = ''
    await amlReports.load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  if (canDispositionRead) void dispositions.load()
  if (canAmlRead) void amlReports.load()
})
</script>

<template>
  <div class="panel">
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <section class="block">
      <h3 class="block__title">处置记录</h3>
      <PayDataTable
        :columns="dispositionColumns"
        :rows="dispositions.rows.value"
        row-key="disposition_no"
        :state="canDispositionRead ? dispositions.status.value : 'forbidden'"
        :loading="dispositions.status.value === 'loading'"
        :error-text="dispositions.errorMessage.value"
        empty-text="没有处置记录；限制收款、限额、冻结等动作都在此登记"
        empty-art
        @retry="dispositions.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'deadline'">
            {{ formatDateTime(record.deadline as string | null) }}
          </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <DictText
          v-else-if="column.key === 'report_type'"
          kind="reportType"
          :code="record['report_type'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
      </PayDataTable>

      <div v-if="canDispositionWrite" class="form-grid">
        <label class="field"><span>租户</span><input v-model="dispositionDraft.tenant_id" /></label>
        <label class="field"><span>商户</span><input v-model="dispositionDraft.mch_no" /></label>
        <label class="field"
          ><span>处置人</span><input v-model="dispositionDraft.operator"
        /></label>
        <label class="field"
          ><span>范围</span><input v-model="dispositionDraft.scope" placeholder="如 TERMINAL"
        /></label>
        <label class="field"
          ><span>范围值</span><input v-model="dispositionDraft.scope_value"
        /></label>
        <label class="field"
          ><span>到期</span><input v-model="dispositionDraft.deadline" placeholder="ISO 时间"
        /></label>
        <label class="field is-wide"
          ><span>原因</span><input v-model="dispositionDraft.reason"
        /></label>
        <button type="button" class="button" :disabled="saving" @click="submitDisposition">
          提交处置
        </button>
      </div>
    </section>

    <section class="block">
      <h3 class="block__title">反洗钱（AML）报送</h3>
      <PayDataTable
        :columns="amlColumns"
        :rows="amlReports.rows.value"
        row-key="report_no"
        :state="canAmlRead ? amlReports.status.value : 'forbidden'"
        :loading="amlReports.status.value === 'loading'"
        :error-text="amlReports.errorMessage.value"
        empty-text="没有报送记录"
        @retry="amlReports.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'submitted_at'">
            {{ formatDateTime(record.submitted_at as string | null) }}
          </span>
          <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
      </PayDataTable>

      <div v-if="canAmlWrite" class="form-grid">
        <label class="field"><span>报送号</span><input v-model="amlDraft.report_no" /></label>
        <label class="field"><span>租户</span><input v-model="amlDraft.tenant_id" /></label>
        <label class="field"><span>商户</span><input v-model="amlDraft.mch_no" /></label>
        <label class="field">
          <span>类型</span>
          <select v-model="amlDraft.report_type">
            <option value="SUSPICIOUS">可疑交易</option>
            <option value="LARGE">大额交易</option>
          </select>
        </label>
        <label class="field"
          ><span>金额（分）</span><input v-model="amlDraft.amount_fen" inputmode="numeric"
        /></label>
        <label class="field"
          ><span>关联交易号</span><input v-model="amlDraft.tx_refs" placeholder="逗号分隔"
        /></label>
        <label class="field"><span>接收方</span><input v-model="amlDraft.receiver" /></label>
        <button type="button" class="button" :disabled="saving" @click="submitAml">提交报送</button>
      </div>
    </section>

    <RiskJudicialPanel
      :readonly="readonly"
      :can-read="canJudicialRead"
      :can-execute="canJudicialExecute"
    />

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

.field.is-wide {
  grid-column: span 2;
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
