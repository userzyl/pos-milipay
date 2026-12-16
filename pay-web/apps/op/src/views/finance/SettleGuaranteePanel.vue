<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, formatMoney } from '@pos-web/shared'
import { PayModal, PayStatStrip, type PayStatItem } from '@pos-web/ui'
import {
  fetchGuarantee,
  guaranteeAction,
  type GuaranteeFlowRecord,
  type GuaranteeView
} from '@/api/settle'
import { session } from '@/stores/instance'

/** 保证金台账：应缴/可用/冻结/已扣/缺口，四动作均留流水与审批单号。 */
const auth = session().auth
const readonly = auth.readonly === true
const canWrite = auth.can('finance.settlement.write') && !readonly

const query = reactive({ tenant_id: '', sp_no: '' })
const view = ref<GuaranteeView | null>(null)
const flow = ref<GuaranteeFlowRecord | null>(null)
const actionError = ref('')
const actionHint = ref('')
const loading = ref(false)
const showForm = ref(false)

const draft = reactive({
  action: 'pay' as 'pay' | 'freeze' | 'deduct' | 'refund',
  amount_fen: '',
  ref_no: '',
  approval_no: ''
})

const stats = computed<readonly PayStatItem[]>(() => {
  const value = view.value
  if (!value) return []
  return [
    { label: '应缴', value: formatMoney({ amountFen: value.required }) },
    { label: '可用', value: formatMoney({ amountFen: value.available }) },
    { label: '冻结', value: formatMoney({ amountFen: value.frozen }) },
    { label: '已扣', value: formatMoney({ amountFen: value.deducted }) },
    {
      label: '缺口',
      value: formatMoney({ amountFen: value.shortfall }),
      tone: value.shortfall > 0 ? 'warn' : 'neutral'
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

async function load(): Promise<void> {
  if (!query.tenant_id || !query.sp_no) {
    actionError.value = '租户与服务商号必填'
    return
  }
  actionError.value = ''
  loading.value = true
  try {
    view.value = await fetchGuarantee(query.tenant_id, query.sp_no)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

async function submit(): Promise<void> {
  if (!query.tenant_id || !query.sp_no || !draft.amount_fen) {
    actionError.value = '租户、服务商号、金额必填'
    return
  }
  if ((draft.action === 'deduct' || draft.action === 'refund') && !draft.approval_no) {
    actionError.value = '抵扣与退还必须填写审批单号'
    return
  }
  actionError.value = ''
  actionHint.value = ''
  loading.value = true
  try {
    flow.value = await guaranteeAction(
      draft.action,
      {
        tenant_id: query.tenant_id,
        sp_no: query.sp_no,
        amount_fen: Number(draft.amount_fen),
        ref_no: draft.ref_no || undefined,
        approval_no: draft.approval_no || undefined
      },
      createIdempotencyKey()
    )
    actionHint.value = `已提交 ${flow.value.biz_type} 流水 ${flow.value.flow_no}`
      showForm.value = false
    view.value = await fetchGuarantee(query.tenant_id, query.sp_no)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="panel">
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionHint" class="page__hint">{{ actionHint }}</p>

    <div class="panel__bar">
      <label class="field">
        <span>租户</span>
        <input v-model="query.tenant_id" />
      </label>
      <label class="field">
        <span>服务商号</span>
        <input v-model="query.sp_no" />
      </label>
      <button type="button" class="button is-ghost" :disabled="loading" @click="load">
        查询台账
      </button>
      <button v-if="canWrite" type="button" class="button" @click="showForm = true">保证金操作</button>
    </div>

    <PayStatStrip v-if="view" :items="stats" label="保证金台账" />

    <PayModal
      :open="showForm && canWrite"
      title="保证金操作"
      width="md"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="submit">
      <label class="field">
        <span>动作</span>
        <select v-model="draft.action">
          <option value="pay">充缴</option>
          <option value="freeze">冻结</option>
          <option value="deduct">抵扣</option>
          <option value="refund">退还</option>
        </select>
      </label>
      <label class="field">
        <span>金额（分）</span>
        <input v-model="draft.amount_fen" type="number" min="1" />
      </label>
      <label class="field">
        <span>关联单据</span>
        <input v-model="draft.ref_no" />
      </label>
      <label class="field">
        <span>审批单号</span>
        <input v-model="draft.approval_no" :disabled="draft.action !== 'deduct' && draft.action !== 'refund'" />
      </label>
      <button type="submit" class="button" :disabled="loading">提交</button>
    </form>
    </PayModal>

    <p v-if="flow" class="panel__note">
      最近流水：{{ flow.flow_no }} / {{ flow.biz_type }} / 变动后可用
      {{ formatMoney({ amountFen: flow.balance_after_fen }) }} / 操作人 {{ flow.operator }}
    </p>
    <p class="panel__note">
      充值、冻结、抵扣、退还均写 guarantee_flow 平台流水；平台写失败会落补偿任务，需核对后再通知服务商。
    </p>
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
