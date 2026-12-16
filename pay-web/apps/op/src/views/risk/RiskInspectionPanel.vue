<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {PayDataTable, type PayTableColumn } from '@pos-web/ui'
import {
  changeRiskLevel,
  createRiskInspection,
  fetchRiskInspections,
  fetchRiskLevelHistory,
  type RiskInspection,
  type RiskLevelRecord
} from '@/api/risk'
import { session } from '@/stores/instance'

/** 巡检任务与风险评级（12 §12.3–12.4）：巡检留痕，评级可解释。 */
const auth = session().auth
const readonly = auth.readonly === true
const canInspectRead = auth.can('risk.inspection.read')
const canInspectWrite = auth.can('risk.inspection.write') && !readonly
const canLevelRead = auth.can('risk.level.read')

const inspections = useList<RiskInspection>(() => fetchRiskInspections({}))
const levelRows = ref<readonly RiskLevelRecord[]>([])
const levelLoading = ref(false)
const levelError = ref('')
const saving = ref(false)
const actionError = ref('')

const inspectDraft = reactive({
  tenant_id: '',
  mch_no: '',
  inspect_type: 'ROUTINE',
  trigger_ref: '',
  result: 'PASS',
  findings: '',
  inspector: ''
})
const levelQuery = reactive({ tenant_id: '', mch_no: '' })
const levelDraft = reactive({ target_level: 'L2', score: '', basis: '', operator: '' })

const inspectColumns: readonly PayTableColumn[] = [
  { key: 'inspect_no', title: '巡检号', dataIndex: 'inspect_no', width: 150 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'mch_no', title: '商户', dataIndex: 'mch_no', width: 120 },
  { key: 'inspect_type', title: '类型', dataIndex: 'inspect_type', width: 100 },
  { key: 'result', title: '结果', dataIndex: 'result', width: 90 },
  { key: 'inspector', title: '巡检人', dataIndex: 'inspector', width: 110 },
  { key: 'inspected_at', title: '巡检时间', dataIndex: 'inspected_at', width: 160 },
  { key: 'next_at', title: '下次', dataIndex: 'next_at', width: 160 }
]

const levelColumns: readonly PayTableColumn[] = [
  { key: 'level_no', title: '评级号', dataIndex: 'level_no', width: 140 },
  { key: 'changed_from', title: '原等级', dataIndex: 'changed_from', width: 90 },
  { key: 'level', title: '现等级', dataIndex: 'level', width: 90 },
  { key: 'score', title: '分值', dataIndex: 'score', width: 80, align: 'right' },
  { key: 'basis', title: '依据', dataIndex: 'basis', width: 200 },
  { key: 'operator', title: '操作人', dataIndex: 'operator', width: 110 },
  { key: 'changed_at', title: '变更时间', dataIndex: 'changed_at', width: 160 }
]

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function createInspection(): Promise<void> {
  if (!inspectDraft.tenant_id || !inspectDraft.mch_no || !inspectDraft.inspector) {
    actionError.value = '租户、商户与巡检人都必须填写'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await createRiskInspection(
      {
        tenant_id: inspectDraft.tenant_id,
        mch_no: inspectDraft.mch_no,
        inspect_type: inspectDraft.inspect_type,
        trigger_ref: inspectDraft.trigger_ref || undefined,
        result: inspectDraft.result,
        findings: inspectDraft.findings || undefined,
        inspector: inspectDraft.inspector
      },
      createIdempotencyKey()
    )
    inspectDraft.findings = ''
    await inspections.load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function loadLevels(): Promise<void> {
  if (!levelQuery.tenant_id || !levelQuery.mch_no) {
    levelError.value = '请先填写租户与商户号'
    return
  }
  levelLoading.value = true
  levelError.value = ''
  try {
    levelRows.value = await fetchRiskLevelHistory(levelQuery.tenant_id, levelQuery.mch_no)
  } catch (caught) {
    levelError.value = errorOf(caught)
  } finally {
    levelLoading.value = false
  }
}

async function changeLevel(): Promise<void> {
  if (!levelQuery.tenant_id || !levelQuery.mch_no || !levelDraft.basis) {
    levelError.value = '改级必须填写依据，否则事后无法解释'
    return
  }
  levelError.value = ''
  saving.value = true
  try {
    await changeRiskLevel(
      {
        tenant_id: levelQuery.tenant_id,
        mch_no: levelQuery.mch_no,
        target_level: levelDraft.target_level,
        score: levelDraft.score ? Number(levelDraft.score) : undefined,
        basis: levelDraft.basis,
        operator: levelDraft.operator,
        manual: true
      },
      createIdempotencyKey()
    )
    levelDraft.basis = ''
    await loadLevels()
  } catch (caught) {
    levelError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  if (canInspectRead) void inspections.load()
})
</script>

<template>
  <div class="panel">
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <section class="block">
      <h3 class="block__title">巡检任务</h3>
      <PayDataTable
        :columns="inspectColumns"
        :rows="inspections.rows.value"
        row-key="inspect_no"
        :state="canInspectRead ? inspections.status.value : 'forbidden'"
        :loading="inspections.status.value === 'loading'"
        :error-text="inspections.errorMessage.value"
        empty-text="没有巡检记录；例行与触发式巡检都登记在这里"
        empty-art
        @retry="inspections.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'inspected_at' || column.key === 'next_at'">
            {{ formatDateTime(record[column.key] as string | null) }}
          </span>
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
      </PayDataTable>

      <div v-if="canInspectWrite" class="form-grid">
        <label class="field"><span>租户</span><input v-model="inspectDraft.tenant_id" /></label>
        <label class="field"><span>商户</span><input v-model="inspectDraft.mch_no" /></label>
        <label class="field">
          <span>巡检类型</span>
          <select v-model="inspectDraft.inspect_type">
            <option value="ROUTINE">例行</option>
            <option value="TRIGGERED">触发式</option>
            <option value="OFFSITE">非现场</option>
          </select>
        </label>
        <label class="field">
          <span>结果</span>
          <select v-model="inspectDraft.result">
            <option value="PASS">通过</option>
            <option value="RISK">发现风险</option>
            <option value="PENDING">待补充</option>
          </select>
        </label>
        <label class="field"
          ><span>触发来源</span><input v-model="inspectDraft.trigger_ref"
        /></label>
        <label class="field"><span>巡检人</span><input v-model="inspectDraft.inspector" /></label>
        <label class="field is-wide"
          ><span>发现</span><input v-model="inspectDraft.findings"
        /></label>
        <button type="button" class="button" :disabled="saving" @click="createInspection">
          登记巡检
        </button>
      </div>
    </section>

    <section v-if="canLevelRead" class="block">
      <h3 class="block__title">风险评级</h3>
      <div class="panel__bar">
        <label class="field"><span>租户</span><input v-model="levelQuery.tenant_id" /></label>
        <label class="field"><span>商户</span><input v-model="levelQuery.mch_no" /></label>
        <button type="button" class="button" :disabled="levelLoading" @click="loadLevels">
          查询评级历史
        </button>
      </div>

      <p v-if="levelError" class="page__error" role="alert">{{ levelError }}</p>

      <PayDataTable
        :columns="levelColumns"
        :rows="levelRows"
        row-key="level_no"
        state="empty"
        :loading="levelLoading"
        empty-text="填写租户与商户号后查询：评级变化必须能追溯到依据"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'changed_at'">
            {{ formatDateTime(record.changed_at as string | null) }}
          </span>
          <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
      </PayDataTable>

      <div class="form-grid">
        <label class="field">
          <span>目标等级</span>
          <select v-model="levelDraft.target_level">
            <option value="L1">L1 低</option>
            <option value="L2">L2 中</option>
            <option value="L3">L3 较高</option>
            <option value="L4">L4 高</option>
          </select>
        </label>
        <label class="field"
          ><span>分值</span><input v-model="levelDraft.score" inputmode="numeric"
        /></label>
        <label class="field"><span>操作人</span><input v-model="levelDraft.operator" /></label>
        <label class="field is-wide"
          ><span>依据</span><input v-model="levelDraft.basis" placeholder="必填，写清触发原因"
        /></label>
        <button type="button" class="button" :disabled="saving" @click="changeLevel">
          提交改级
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

.panel__bar {
  display: flex;
  gap: 12px;
  align-items: end;
  flex-wrap: wrap;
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
