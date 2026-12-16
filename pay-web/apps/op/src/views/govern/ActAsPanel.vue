<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { describeRequestError } from '@pos-web/shared'
import { PayDataTable, PayDrawer } from '@pos-web/ui'
import {
  applyActAs,
  decideActAs,
  fetchActAsRequests,
  type ActAsRequestRow
} from '@/api/govern'
import { session } from '@/stores/instance'

/**
 * §15.2 代操作：申请 → 双人复核 → 进入/退出审计。
 *
 * 页面只负责发起与审批；进入只读浏览仍由 view-as 校验密码 + 审批单号，
 * 单次最长 24 小时，资金划付与调账不允许代操作（后端双重拦截）。
 */
const auth = session().auth
const canApply = auth.can('gov.actas.apply')
const canApprove = auth.can('gov.actas.approve')
const rows = ref<readonly ActAsRequestRow[]>([])
const loading = ref(false)
const error = ref('')
const showApply = ref(false)
const actionError = ref('')
const form = reactive({
  target_tenant_id: '',
  reason: '',
  scope_json: '{"pages":[]}',
  start_at: '',
  expire_at: ''
})

const COLUMNS = [
  { key: 'request_no', title: '申请号', width: 170 },
  { key: 'target_tenant_id', title: '被代理租户', width: 140 },
  { key: 'reason', title: '原因' },
  { key: 'status', title: '状态', width: 100 },
  { key: 'approver1_id', title: '复核人 1', width: 120 },
  { key: 'approver2_id', title: '复核人 2', width: 120 },
  { key: 'approval_no', title: '审批单号', width: 160 }
] as const

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const page = await fetchActAsRequests({ page: 1, size: 50 })
    rows.value = [...page.list]
  } catch (caught) {
    error.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function submitApply(): Promise<void> {
  actionError.value = ''
  if (!form.target_tenant_id.trim() || !form.reason.trim() || !form.expire_at) {
    actionError.value = '被代理租户、原因、失效时间必填'
    return
  }
  try {
    await applyActAs(
      {
        target_tenant_id: form.target_tenant_id.trim(),
        reason: form.reason.trim(),
        scope_json: form.scope_json,
        start_at: form.start_at || new Date().toISOString(),
        expire_at: form.expire_at
      },
      `actas-${Date.now()}`
    )
    showApply.value = false
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function decide(row: ActAsRequestRow, decision: 'APPROVE' | 'REJECT'): Promise<void> {
  actionError.value = ''
  try {
    await decideActAs(row.request_no, decision, `actas-decide-${Date.now()}`)
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

onMounted(() => {
  if (canApply || canApprove) void load()
})
</script>

<template>
  <section class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">代操作</h2>
        <p class="panel__hint">
          双人复核 + 原因必填 + 指定被代理租户 + 单次最长 24 小时；资金划付与调账禁止代操作。
          进入与退出各记一条审计（实际操作人 + 被代理租户）。
        </p>
      </div>
      <button v-if="canApply" type="button" class="panel__btn" @click="showApply = true">
        发起代操作
      </button>
    </header>

    <p v-if="actionError" class="panel__warn">{{ actionError }}</p>

    <PayDataTable
      :columns="COLUMNS"
      :rows="rows"
      row-key="request_no"
      :state="!canApply && !canApprove ? 'forbidden' : error ? 'error' : 'ready'"
      :loading="loading"
      :error-text="error"
      :total="rows.length"
      @retry="load"
    >
      <template #actions="{ record }">
        <span v-if="canApprove && record.status === 'PENDING'">
          <button type="button" class="link" @click="decide(record as unknown as ActAsRequestRow, 'APPROVE')">
            复核通过
          </button>
          <button type="button" class="link" @click="decide(record as unknown as ActAsRequestRow, 'REJECT')">
            驳回
          </button>
        </span>
        <span v-else>—</span>
      </template>
    </PayDataTable>

    <PayDrawer
      :open="showApply"
      title="发起代操作"
      subtitle="单次最长 24 小时；资金划付与调账不允许代操作"
      width="md"
      @close="showApply = false"
    >
      <div class="modal__panel role-form">
        <label>被代理租户<input v-model="form.target_tenant_id" /></label>
        <label>原因<input v-model="form.reason" /></label>
        <label>范围（JSON 快照，服务端脱敏）<input v-model="form.scope_json" /></label>
        <label>生效时间<input v-model="form.start_at" type="datetime-local" /></label>
        <label>失效时间（≤24h）<input v-model="form.expire_at" type="datetime-local" /></label>
        <div class="modal__actions">
          <button type="button" class="panel__btn" @click="submitApply">提交</button>
          <button type="button" class="link" @click="showApply = false">取消</button>
        </div>
      </div>
    </PayDrawer>
  </section>
</template>

<style scoped>
.panel {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--radius-md);
}

.panel__head {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.panel__title {
  margin: 0 0 4px;
  font-size: var(--text-section);
}

.panel__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.panel__warn {
  color: var(--warn, #b42318);
  font-size: 12px;
}

.panel__btn {
  height: 32px;
  padding: 0 12px;
  color: #fff;
  background: var(--accent);
  border: 0;
  border-radius: 8px;
  cursor: pointer;
}

.link {
  margin-right: 8px;
  color: var(--accent);
  background: none;
  border: 0;
  cursor: pointer;
}

.modal {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  place-items: center;
  background: rgb(6 17 31 / 55%);
}

.modal__panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: min(420px, 92vw);
  padding: 20px;
  background: var(--bg);
  border-radius: 12px;
}

.modal__panel label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}

.modal__panel input {
  height: 34px;
  padding: 0 8px;
  font: inherit;
  border: 1px solid var(--border-strong);
  border-radius: 8px;
}

.modal__actions {
  display: flex;
  gap: 12px;
  align-items: center;
}

.role-form {
  width: auto;
  max-width: none;
  max-height: none;
  padding: 0;
  overflow: visible;
  background: transparent;
}
</style>
