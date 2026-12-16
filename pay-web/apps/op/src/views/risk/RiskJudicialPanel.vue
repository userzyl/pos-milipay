<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {PayDataTable, type PayTableColumn } from '@pos-web/ui'
import { executeJudicialAssist, fetchJudicialAssists, type JudicialAssist } from '@/api/risk'

/**
 * 司法协查（`RiskDispositionPanel` 子组件，需求 §12.5）。
 *
 * 一条不可让步的规则：**执行必须双人**，且两人不能是同一个账号。
 * 这不是"建议"，是司法协查的留痕底线——单人执行等于没人见证。
 * 所以前端在提交前就拦住 `executor1 === executor2`，而不是等接口报错。
 */
const props = defineProps<{
  readonly: boolean
  canRead: boolean
  canExecute: boolean
}>()

const assists = useList<JudicialAssist>(() => fetchJudicialAssists())
const saving = ref(false)
const actionError = ref('')

const draft = reactive({
  assist_no: '',
  executor1: '',
  executor2: '',
  result: '',
  record_ref: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'assist_no', title: '协查号', dataIndex: 'assist_no', width: 150 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'agency', title: '协查机关', dataIndex: 'agency', width: 180 },
  { key: 'content', title: '协查内容', dataIndex: 'content', width: 220 },
  { key: 'received_at', title: '来函时间', dataIndex: 'received_at', width: 160 },
  { key: 'executed_at', title: '执行时间', dataIndex: 'executed_at', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

function pick(row: Record<string, unknown>): void {
  draft.assist_no = String(row['assist_no'] ?? '')
  actionError.value = ''
}

async function submit(): Promise<void> {
  if (!draft.assist_no || !draft.executor1 || !draft.executor2) {
    actionError.value = '协查号与两名执行人都必填'
    return
  }
  // 双人复核的底线：同一账号填两次不算双人。
  if (draft.executor1 === draft.executor2) {
    actionError.value = '执行人一与执行人二不能是同一个账号'
    return
  }
  saving.value = true
  actionError.value = ''
  try {
    await executeJudicialAssist({ ...draft }, createIdempotencyKey())
    draft.assist_no = ''
    draft.executor1 = ''
    draft.executor2 = ''
    draft.result = ''
    draft.record_ref = ''
    await assists.load()
  } catch (caught) {
    actionError.value =
      caught instanceof Error
        ? `${caught.message}${
            'requestId' in caught && typeof caught.requestId === 'string'
              ? `（request_id：${caught.requestId}）`
              : ''
          }`
        : '登记失败，请稍后重试'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section v-if="props.canRead" class="block">
    <h3 class="block__title">司法协查</h3>
    <PayDataTable
      :columns="columns"
      :rows="assists.rows.value"
      row-key="assist_no"
      :total="assists.rows.value.length"
      :state="assists.status.value"
      :loading="assists.status.value === 'loading'"
      :error-text="assists.errorMessage.value"
      empty-text="没有协查记录"
      @retry="assists.load"
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'executed_at' || column.key === 'received_at'">
          {{ formatDateTime(record[column.key] as string | null) }}
        </span>
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>
      <template #actions="{ record }">
        <button
          v-if="props.canExecute && !record.executed_at"
          type="button"
          class="link-button"
          @click="pick(record)"
        >
          执行
        </button>
      </template>
    </PayDataTable>

    <div v-if="props.canExecute" class="form-grid">
      <label class="field"><span>协查号</span><input v-model="draft.assist_no" /></label>
      <label class="field"><span>执行人一</span><input v-model="draft.executor1" /></label>
      <label class="field"><span>执行人二</span><input v-model="draft.executor2" /></label>
      <label class="field"><span>结果</span><input v-model="draft.result" /></label>
      <label class="field"><span>回执引用</span><input v-model="draft.record_ref" /></label>
      <button type="button" class="button" :disabled="saving" @click="submit">
        {{ saving ? '登记中…' : '登记执行' }}
      </button>
    </div>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
  </section>
</template>

<style scoped>
.block {
  padding-top: 12px;
  border-top: 1px solid var(--border);
}

.block__title {
  margin: 0 0 10px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.button {
  height: 30px;
  padding: 0 14px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.link-button {
  padding: 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
