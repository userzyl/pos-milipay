<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, displayValue } from '@pos-web/shared'
import {DictText, PayDataTable, PayStatusTag, type PayTableColumn   } from '@pos-web/ui'
import { advanceAdminApplyment, fetchAdminApplyments, type ApplyView } from '@/api/merchant'

/** P-OP-03 进件申请子面板：applyments + advance。 */
const props = withDefaults(
  defineProps<{
    canRead?: boolean
    canAdvance?: boolean
  }>(),
  {
    canRead: true,
    canAdvance: true
  }
)

const filters = reactive({ tenant_id: '', mch_no: '' })
const queried = ref(false)
const actionError = ref('')
const stepDraft = reactive<Record<string, string>>({})
const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<ApplyView>(() =>
  fetchAdminApplyments({
    tenant_id: filters.tenant_id,
    mch_no: filters.mch_no || undefined
  })
)

const NEXT_STEP: Readonly<Record<string, readonly string[]>> = {
  SUBMITTED: ['REVIEWING', 'REJECTED'],
  REVIEWING: ['REPORTING', 'SUPPLEMENT', 'REJECTED'],
  REPORTING: ['APPROVED', 'SUPPLEMENT', 'REJECTED'],
  SUPPLEMENT: ['REVIEWING', 'REJECTED'],
  APPROVED: ['ACTIVATED'],
  REJECTED: [],
  ACTIVATED: []
}

const columns: readonly PayTableColumn[] = [
  { key: 'apply_no', title: '进件单号', dataIndex: 'apply_no', width: 190 },
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 150 },
  { key: 'entry_mode', title: '入口模式', dataIndex: 'entry_mode', width: 100 },
  { key: 'step', title: '步骤', dataIndex: 'step', width: 110 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 230 }
]

function nextSteps(step: string): readonly string[] {
  return NEXT_STEP[step] ?? []
}

function onQuery(): void {
  if (!props.canRead) {
    actionError.value = '无权限查询进件'
    return
  }
  if (!filters.tenant_id.trim()) {
    actionError.value = '查询进件必须填写租户 ID'
    return
  }
  actionError.value = ''
  queried.value = true
  void load()
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function advance(row: Record<string, unknown>): Promise<void> {
  const applyNo = String(row['apply_no'] ?? '')
  const target = stepDraft[applyNo] ?? ''
  if (!target) {
    actionError.value = '请选择目标步骤'
    return
  }
  actionError.value = ''
  try {
    await advanceAdminApplyment({ apply_no: applyNo, target_step: target }, createIdempotencyKey())
    stepDraft[applyNo] = ''
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}
</script>

<template>
  <section class="applyments">
    <header class="applyments__header">
      <h2 class="applyments__title">进件申请</h2>
      <p class="applyments__hint">按租户查询；推进步骤受状态机约束。</p>
    </header>

    <form class="applyments__filters" @submit.prevent="onQuery">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="必填" />
      </label>
      <label class="field">
        <span>商户号</span>
        <input v-model="filters.mch_no" placeholder="可选" />
      </label>
      <button type="submit" class="primary-button" :disabled="!canRead">查询进件</button>
    </form>

    <p v-if="actionError" class="applyments__error" role="alert">{{ actionError }}</p>

    <p v-if="!queried" class="applyments__idle">输入租户 ID 后查询进件申请。</p>
    <PayDataTable
      v-else
      :columns="columns"
      :rows="rows"
      row-key="apply_no"
      :state="listStatus"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无进件申请"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'step'"
          kind="applyment"
          :code="String(record.step ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="applyment"
          :code="String(record.status ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <DictText
          v-else-if="column.key === 'entry_mode'"
          kind="entryMode"
          :code="record['entry_mode'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>

      <template #actions="{ record }">
        <template v-if="canAdvance && nextSteps(String(record.step ?? '')).length > 0">
          <select v-model="stepDraft[String(record.apply_no ?? '')]" class="step-select">
            <option value="">目标步骤</option>
            <option v-for="step in nextSteps(String(record.step ?? ''))" :key="step" :value="step">
              {{ step }}
            </option>
          </select>
          <button type="button" class="link-button" @click="advance(record)">推进</button>
        </template>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.applyments {
  padding: 16px;
  margin-top: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.applyments__header {
  margin-bottom: 12px;
}

.applyments__title {
  margin: 0 0 4px;
  font-size: 16px;
}

.applyments__hint {
  margin: 0;
  color: var(--pay-color-text-secondary);
  font-size: 13px;
}

.applyments__filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  margin-bottom: 12px;
}

.field input {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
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

.applyments__error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--pay-color-danger);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--pay-radius);
}

.applyments__idle {
  color: var(--pay-color-text-secondary);
}

.step-select {
  height: 28px;
  padding: 0 6px;
  margin-right: 6px;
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
