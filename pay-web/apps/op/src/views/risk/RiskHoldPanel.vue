<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {DictText, PayDataTable, PayStatStrip, type PayStatItem, type PayTableColumn, PayStatusTag   } from '@pos-web/ui'
import {
  fetchRiskEvidences,
  fetchRiskHolds,
  generateRiskEvidence,
  registerRiskHold,
  releaseRiskHold,
  type EvidencePackage,
  type LegalHold,
  LEGAL_HOLD_SCOPE_LABEL,
  type LegalHoldScopeType
} from '@/api/risk'
import { session } from '@/stores/instance'

/** 司法保全与取证（08 §3 ⑧、12 §12.5）：先冻、后证、再定。 */
const auth = session().auth
const readonly = auth.readonly === true
const canHoldRead = auth.can('risk.hold.read')
const canHoldWrite = auth.can('risk.hold.write') && !readonly
const canRelease = auth.can('risk.hold.release') && !readonly
const canEvidenceRead = auth.can('risk.evidence.read')
const canEvidenceWrite = auth.can('risk.evidence.write') && !readonly

const activeHoldNo = ref('')
const holds = useList<LegalHold>(() => fetchRiskHolds({}))
const evidences = useList<EvidencePackage>(() =>
  fetchRiskEvidences({ hold_no: activeHoldNo.value || undefined })
)
const saving = ref(false)
const actionError = ref('')

/*
 * 字段对齐后端 LegalHoldService.RegisterCommand（§12.5）。
 * 保全必须能回答四件事：冻谁的（tenant_id）、冻哪一类（scope_type）、
 * 具体哪一条（scope_ref）、凭什么冻（authority + doc_ref + reason）。
 * 缺任一项都无法执行，也无法在事后解释为什么冻了它。
 */
const holdDraft = reactive({
  tenant_id: '',
  scope_type: 'TENANT' as LegalHoldScopeType,
  scope_ref: '',
  reason: '',
  authority: '',
  doc_ref: ''
})
const evidenceDraft = reactive({
  tenant_id: '',
  hold_no: '',
  scope: '',
  row_cnt: '',
  file_ref: '',
  file_hash: '',
  generated_by: '',
  approved_by: '',
  purpose: ''
})

const holdColumns: readonly PayTableColumn[] = [
  { key: 'hold_no', title: '保全号', dataIndex: 'hold_no', width: 150 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'scope_type', title: '范围', dataIndex: 'scope_type', width: 100 },
  { key: 'authority', title: '发起机关', dataIndex: 'authority', width: 140 },
  { key: 'doc_ref', title: '文书号', dataIndex: 'doc_ref', width: 150 },
  { key: 'registered_at', title: '登记时间', dataIndex: 'registered_at', width: 160 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 120 }
]

const evidenceColumns: readonly PayTableColumn[] = [
  { key: 'package_no', title: '取证包号', dataIndex: 'package_no', width: 160 },
  { key: 'hold_no', title: '关联保全号', dataIndex: 'hold_no', width: 150 },
  { key: 'row_cnt', title: '行数', dataIndex: 'row_cnt', width: 80, align: 'right' },
  { key: 'file_hash', title: '文件摘要', dataIndex: 'file_hash', width: 200 },
  { key: 'approved_by', title: '复核人', dataIndex: 'approved_by', width: 110 },
  { key: 'generated_at', title: '生成时间', dataIndex: 'generated_at', width: 160 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = holds.rows.value
  const active = all.filter((row) => row.status !== 'RELEASED' && row.status !== 'CLOSED').length
  const released = all.length - active
  return [
    { label: '保全记录', value: String(all.length), unit: '条' },
    { label: '在保', value: String(active), unit: '条', tone: active > 0 ? 'warn' : 'neutral' },
    { label: '已解保', value: String(released), unit: '条' },
    { label: '取证包', value: String(evidences.rows.value.length), unit: '个' }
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

async function register(): Promise<void> {
  if (
    !holdDraft.tenant_id ||
    !holdDraft.scope_ref ||
    !holdDraft.authority ||
    !holdDraft.doc_ref ||
    !holdDraft.reason
  ) {
    actionError.value =
      '租户、保全范围、发起机关、文书号、保全理由都必须填写：缺任一项既无法执行，也无法事后解释'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await registerRiskHold({ ...holdDraft }, createIdempotencyKey())
    holdDraft.tenant_id = ''
    holdDraft.scope_ref = ''
    holdDraft.authority = ''
    holdDraft.doc_ref = ''
    holdDraft.reason = ''
    await holds.load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function release(row: Record<string, unknown>): Promise<void> {
  const holdNo = String(row['hold_no'] ?? '')
  const approver = window.prompt(`解保 ${holdNo} 的审批人（会写入审计）：`)
  if (!approver) return
  if (!window.confirm(`确认解保 ${holdNo}？解保后资金与单据恢复流转。`)) return
  actionError.value = ''
  saving.value = true
  try {
    await releaseRiskHold(holdNo, approver, createIdempotencyKey())
    await holds.load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

function filterEvidence(holdNo: string): void {
  activeHoldNo.value = holdNo
  void evidences.load()
}

async function generate(): Promise<void> {
  if (!evidenceDraft.tenant_id || !evidenceDraft.hold_no || !evidenceDraft.file_hash) {
    actionError.value = '租户、保全号与文件摘要必须填写'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await generateRiskEvidence(
      {
        tenant_id: evidenceDraft.tenant_id,
        hold_no: evidenceDraft.hold_no,
        scope: evidenceDraft.scope,
        row_cnt: Number(evidenceDraft.row_cnt || 0),
        file_ref: evidenceDraft.file_ref,
        file_hash: evidenceDraft.file_hash,
        generated_by: evidenceDraft.generated_by,
        approved_by: evidenceDraft.approved_by,
        purpose: evidenceDraft.purpose
      },
      createIdempotencyKey()
    )
    await evidences.load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void holds.load()
  if (canEvidenceRead) void evidences.load()
})
</script>

<template>
  <div class="panel">
    <PayStatStrip :items="stats" label="保全概览" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="holdColumns"
      :rows="holds.rows.value"
      row-key="hold_no"
      :state="canHoldRead ? holds.status.value : 'forbidden'"
      :loading="holds.status.value === 'loading'"
      :error-text="holds.errorMessage.value"
      empty-text="没有保全记录；收到司法文书后在此登记"
      empty-art
      @retry="holds.load"
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'registered_at'">
          {{ formatDateTime(record.registered_at as string | null) }}
        </span>
        <span v-else-if="column.key === 'scope_type'">
          <DictText kind="orgType" :code="record.scope_type as string | null | undefined" />
        </span>
        <span v-else-if="column.key === 'status'">
          {{ record.status === 'ACTIVE' ? '在保' : record.status === 'RELEASED' ? '已解除' : '—' }}
        </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>
      <template #actions="{ record }">
        <button
          v-if="canRelease && record.status !== 'RELEASED'"
          type="button"
          class="link-button"
          :disabled="saving"
          @click="release(record)"
        >
          解保
        </button>
        <button
          v-if="canEvidenceRead"
          type="button"
          class="link-button"
          @click="filterEvidence(String(record.hold_no ?? ''))"
        >
          取证包
        </button>
      </template>
    </PayDataTable>

    <div v-if="canHoldWrite" class="form-grid">
      <label class="field">
        <span>租户</span>
        <input v-model="holdDraft.tenant_id" placeholder="如 t200；平台自身为 0" />
      </label>
      <label class="field">
        <span>保全范围类型</span>
        <select v-model="holdDraft.scope_type">
          <option v-for="(label, code) in LEGAL_HOLD_SCOPE_LABEL" :key="code" :value="code">
            {{ label }}
          </option>
        </select>
      </label>
      <label class="field">
        <span>范围具体对象</span>
        <input v-model="holdDraft.scope_ref" placeholder="商户号 / 号源号 / 账户号" />
      </label>
      <label class="field">
        <span>发起机关</span>
        <input v-model="holdDraft.authority" placeholder="法院全称或监管机构，必填" />
      </label>
      <label class="field">
        <span>文书号</span>
        <input v-model="holdDraft.doc_ref" placeholder="必填" />
      </label>
      <label class="field">
        <span>保全理由</span>
        <input v-model="holdDraft.reason" placeholder="案由或监管要求原文，审计追溯用" />
      </label>
      <button type="button" class="button" :disabled="saving" @click="register">登记保全</button>
    </div>

    <template v-if="canEvidenceRead">
      <h3 class="panel__title">
        取证包{{ activeHoldNo ? `（${activeHoldNo}）` : '' }}
        <button v-if="activeHoldNo" type="button" class="link-button" @click="filterEvidence('')">
          查看全部
        </button>
      </h3>
      <PayDataTable
        :columns="evidenceColumns"
        :rows="evidences.rows.value"
        row-key="package_no"
        :state="evidences.status.value"
        :loading="evidences.status.value === 'loading'"
        :error-text="evidences.errorMessage.value"
        empty-text="还没有取证包；先登记保全再生成"
        @retry="evidences.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'generated_at'">
            {{ formatDateTime(record.generated_at as string | null) }}
          </span>
          <span v-else-if="column.key === 'file_hash'">{{ record.file_hash ?? '—' }}</span>
          <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
      </PayDataTable>

      <div v-if="canEvidenceWrite" class="form-grid">
        <label class="field"><span>租户</span><input v-model="evidenceDraft.tenant_id" /></label>
        <label class="field"><span>保全号</span><input v-model="evidenceDraft.hold_no" /></label>
        <label class="field"><span>范围</span><input v-model="evidenceDraft.scope" /></label>
        <label class="field"
          ><span>行数</span><input v-model="evidenceDraft.row_cnt" inputmode="numeric"
        /></label>
        <label class="field"><span>文件位置</span><input v-model="evidenceDraft.file_ref" /></label>
        <label class="field"
          ><span>文件摘要</span><input v-model="evidenceDraft.file_hash" placeholder="SHA-256"
        /></label>
        <label class="field"
          ><span>生成人</span><input v-model="evidenceDraft.generated_by"
        /></label>
        <label class="field"
          ><span>复核人</span><input v-model="evidenceDraft.approved_by"
        /></label>
        <label class="field"><span>用途</span><input v-model="evidenceDraft.purpose" /></label>
        <button type="button" class="button" :disabled="saving" @click="generate">
          生成取证包
        </button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel__title {
  display: flex;
  gap: 10px;
  align-items: baseline;
  margin: 6px 0 0;
  color: var(--ink-2);
  font-weight: 600;
  font-size: var(--text-label);
  letter-spacing: 0.04em;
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
