<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayPageState, PayModal } from '@pos-web/ui'
import { applyMerchantDeactivate } from '@/api/partner-ext'
import { fetchPartnerMerchants, type PartnerMchView } from '@/api/partner'
import { session } from '@/stores/instance'
import DeactivateImpact from './deactivate/DeactivateImpact.vue'
import DeactivateForm from './deactivate/DeactivateForm.vue'

/**
 * P-SP-11 商户停用申请（需求 §6.13.2、AUD-18）。
 *
 * 真实契约：POST /v1/partner/merchants/status，生成停用申请单，审批前商户状态不变。
 *
 * 影响面预览端点（GET /v1/partner/merchants/deactivate-preview）后端不存在，
 * 因此**不伪造数据**：这里降级为「申请前须人工核对影响面」的可归因说明，
 * 由操作者按 DeactivateImpact 的清单自行核对在途/退款/待结算/绑定关系。
 *
 * 三条硬规则：
 * 1. 提交只生成申请单，审批前商户状态不变——服务商无权直接停商户；
 * 2. 提交前必须人工核对影响面（清单常驻，不随选择消失）；
 * 3. 停用后退款、对账、查询、结算四项仍可用——清单里写清。
 */
const auth = session().auth
const canApply = auth.can('sp.merchant.deactivate')

const merchants = ref<readonly PartnerMchView[]>([])
const selectedNo = ref('')
const submitError = ref('')
const submitted = ref<{ op_no: string; note: string } | null>(null)
const submitting = ref(false)
const listError = ref('')

const selected = computed(
  () => merchants.value.find((row) => row.mch_no === selectedNo.value) ?? null
)
const canPick = computed(() => merchants.value.length > 0)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function loadMerchants(): Promise<void> {
  try {
    const page = await fetchPartnerMerchants({ page: 1, page_size: 50 })
    merchants.value = page.list
  } catch (caught) {
    listError.value = errorOf(caught)
  }
}

function onSelect(): void {
  submitted.value = null
  submitError.value = ''
}

async function onSubmit(payload: {
  reasonCode: string
  reason: string
  inTransitConfirmed: boolean
}): Promise<void> {
  const mch = selected.value
  if (!mch) return
  submitting.value = true
  submitError.value = ''
  try {
    // 幂等键在点击那一刻生成，重试复用同一个（F11 §4.2）。
    const result = await applyMerchantDeactivate(
      {
        tenant_id: mch.tenant_id,
        mch_no: mch.mch_no,
        reason_code: payload.reasonCode,
        reason: payload.reason,
        approval_no: null
      },
      createIdempotencyKey()
    )
    submitted.value = {
      op_no: result.op_no,
      note: `申请单已生成（状态 ${result.status}），平台审批通过后才执行停用；审批前商户状态不变。`
    }
  } catch (caught) {
    submitError.value = errorOf(caught)
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadMerchants()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">商户停用申请</h1>
      <p class="page__hint">
        停用商户由平台审批，服务商只能提交申请。提交前请先人工核对影响面：在途交易、未结退款、待结算金额、绑定号源与门店。
      </p>
    </header>

    <PayPageState
      v-if="!canApply"
      state="forbidden"
      description="当前账号没有提交商户停用申请的权限，所以这里不显示申请表单。这不是功能缺失，请联系服务商管理员开通「商户停用申请」权限。"
    />

    <template v-else>
      <section class="block">
        <h2 class="block__title">① 选择商户</h2>
        <p v-if="listError" class="alert" role="alert">{{ listError }}</p>
        <label class="field">
          <span>名下商户</span>
          <select v-model="selectedNo" @change="onSelect">
            <option value="">请选择</option>
            <option v-for="mch in merchants" :key="mch.mch_no" :value="mch.mch_no">
              {{ mch.mch_name }}（{{ mch.mch_no }}）
            </option>
          </select>
        </label>
        <p class="hint">
          服务商只能对自己名下的商户发起申请；跨服务商的商户不会出现在这个列表里。
        </p>
      </section>

      <section class="block">
        <h2 class="block__title">② 申请前须人工核对影响面</h2>
        <DeactivateImpact />
      </section>

      <PayModal
        :open="selected !== null"
        :title="selected ? `填写停用申请 · ${selected.mch_name}` : '填写停用申请'"
        width="md"
        @close="selectedNo = ''"
      >
        <DeactivateForm
          v-if="selected"
          :mch-name="selected.mch_name"
          :submitting="submitting"
          :submit-error="submitError"
          :submitted="submitted"
          @submit="onSubmit"
          @close="selectedNo = ''"
        />
      </PayModal>

      <PayPageState
        v-if="!canPick && !listError"
        state="empty"
        description="当前服务商名下没有商户，因此没有可停用的对象。请先完成代客进件，商户生效后才会出现在这里。"
      />
    </template>
  </section>
</template>

<style scoped>
.block {
  padding: 16px 18px 18px;
  margin-bottom: 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.block__title {
  margin: 0 0 12px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.alert {
  padding: 10px 12px;
  margin: 0 0 10px;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}
</style>
