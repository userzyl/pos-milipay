<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayAmount, PayDataTable, PayModal, PayStatStrip, type PayStatItem, type PayTableColumn } from '@pos-web/ui'
import { createSplit, type SplitOrderRecord } from '@/api/settle'
import { session } from '@/stores/instance'

/** 分账：录入支付单与接收方，提交后展示渠道分账结果；金额与比例二选一。 */
const auth = session().auth
const readonly = auth.readonly === true
const canCreate = auth.can('finance.split.create') && !readonly

const rows = ref<SplitOrderRecord[]>([])
const actionError = ref('')
const actionHint = ref('')
const saving = ref(false)
const showForm = ref(false)

const draft = reactive({
  tenant_id: '',
  pay_no: '',
  out_split_no: '',
  receiver_no: '',
  amount_fen: '',
  ratio_bp: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'split_no', title: '分账单号', dataIndex: 'split_no', width: 170 },
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 170 },
  { key: 'receiver_no', title: '接收方', dataIndex: 'receiver_no', width: 120 },
  { key: 'amount', title: '分账金额', dataIndex: 'amount', width: 130, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const pays = new Set(all.map((row) => row.pay_no))
  return [
    {
      label: '分账单',
      value: String(all.length),
      unit: '笔',
      hint: '本次录入后返回的分账结果，历史分账以服务端为准'
    },
    { label: '涉及支付单', value: String(pays.size), unit: '笔' }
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

async function submit(): Promise<void> {
  if (!draft.tenant_id || !draft.pay_no || !draft.receiver_no) {
    actionError.value = '租户、支付单号、接收方必填'
    return
  }
  if (!draft.amount_fen && !draft.ratio_bp) {
    actionError.value = '分账金额与比例至少填写一项'
    return
  }
  actionError.value = ''
  actionHint.value = ''
  saving.value = true
  try {
    const created = await createSplit(
      {
        tenant_id: draft.tenant_id,
        pay_no: draft.pay_no,
        out_split_no: draft.out_split_no || `SP${Date.now()}`,
        shares: [
          {
            receiver_no: draft.receiver_no,
            amount_fen: Number(draft.amount_fen || 0),
            ratio_bp: draft.ratio_bp ? Number(draft.ratio_bp) : undefined
          }
        ]
      },
      createIdempotencyKey()
    )
    rows.value = [...created, ...rows.value]
    actionHint.value = `已提交 ${created.length} 笔分账`
      showForm.value = false
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="panel">
    <PayStatStrip :items="stats" label="分账概览" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionHint" class="page__hint">{{ actionHint }}</p>

    <div class="panel__bar">
      <button v-if="canCreate" type="button" class="button" @click="showForm = true">新增分账</button>
    </div>

    <PayModal
      :open="showForm && canCreate"
      title="提交分账"
      width="md"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="submit">
      <label class="field">
        <span>租户</span>
        <input v-model="draft.tenant_id" required />
      </label>
      <label class="field">
        <span>支付单号</span>
        <input v-model="draft.pay_no" required />
      </label>
      <label class="field">
        <span>外部分账单号</span>
        <input v-model="draft.out_split_no" placeholder="留空自动生成" />
      </label>
      <label class="field">
        <span>接收方</span>
        <input v-model="draft.receiver_no" required />
      </label>
      <label class="field">
        <span>分账金额（分）</span>
        <input v-model="draft.amount_fen" type="number" min="0" />
      </label>
      <label class="field">
        <span>比例（万分比）</span>
        <input v-model="draft.ratio_bp" type="number" min="0" max="10000" />
      </label>
      <button type="submit" class="button" :disabled="saving">提交分账</button>
    </form>
    </PayModal>

    <p class="panel__note">
      分账成功与否以渠道回执为准；提交后仍需在支付单详情核对分账状态，不得仅凭本页判断资金到账。
    </p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="split_no"
      :state="canCreate ? 'ready' : 'forbidden'"
      :loading="saving"
      empty-text="本页只展示本次提交结果；历史分账请按支付单查询"
      empty-art
    >
      <template #bodyCell="{ column, record }">
        <PayAmount v-if="column.key === 'amount'" :amount-fen="Number(record.amount ?? 0)" />
        <span v-else>{{ record[column.key] ?? '-' }}</span>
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
