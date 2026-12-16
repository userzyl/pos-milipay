<script setup lang="ts">
import { ref } from 'vue'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import { PayPageState, PayModal } from '@pos-web/ui'
import { adjustPartnerRate } from '@/api/partner-ext'
import { session } from '@/stores/instance'
import PartnerRateForm from './rate/PartnerRateForm.vue'

/**
 * P-SP-14 商户费率自助调价（需求 §5.7.5）。
 *
 * 真实契约：POST /v1/partner/rate/self-adjust，六字段
 * {mch_tenant_id, mch_no, rate_bp, floor_bp, cap_bp, step_bp}，越界由服务端直接拒绝。
 *
 * 费率列表端点（GET /v1/partner/rate）后端不存在，因此**不展示假数据**：
 * 页面按 §18.2 L3515 收敛为「归因空态」——说明当前拿不到商户当前费率与合同区间，
 * 由操作者按合同直接填写六字段提交；成本构成永不展示。
 */
const auth = session().auth
const canRead = auth.can('sp.rate.read')
const canWrite = auth.can('sp.rate.write') && auth.readonly !== true

const busy = ref(false)
const submitError = ref('')
const submitOk = ref('')
const showForm = ref(false)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function onSubmit(payload: {
  mchTenantId: string
  mchNo: string
  rateBp: number
  floorBp: number
  capBp: number
  stepBp: number
}): Promise<void> {
  busy.value = true
  submitError.value = ''
  submitOk.value = ''
  try {
    const result = await adjustPartnerRate(
      {
        mch_tenant_id: payload.mchTenantId,
        mch_no: payload.mchNo,
        rate_bp: payload.rateBp,
        floor_bp: payload.floorBp,
        cap_bp: payload.capBp,
        step_bp: payload.stepBp
      },
      createIdempotencyKey()
    )
    // 待生效 ≠ 已生效（需求 §5.7.3 第 3/4 步分离）。
    submitOk.value = `已提交：商户 ${result.mch_no}，版本 ${result.version_no}，状态 ${result.status}，自 ${formatDateTime(result.effective_from)} 生效。生效前新订单仍按旧费率。`
    showForm.value = false
  } catch (caught) {
    submitError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}

</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">商户费率</h1>
      <p class="page__hint">
        你可以在合同给定的区间内自助调价。越界不会被截断，会被服务端直接拒绝；调价生成新版本，历史订单不重算。
      </p>
      <button v-if="canWrite" type="button" class="primary-button" @click="showForm = true">发起调价</button>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有使用商户费率调价的权限，所以这里不显示表单。这不是功能缺失，请联系服务商管理员开通「费率调价」权限。"
    />

    <template v-else>
      <!-- 归因空态：后端无 GET /v1/partner/rate，拿不到当前费率与合同区间，不展示假数据。 -->
      <PayPageState
        state="empty"
        description="当前无法提供商户费率列表。后端没有服务商侧费率查询端点，系统拿不到各商户当前费率与合同区间，因此这里不展示任何「示例费率」；请按你与平台签订的合同在下表直接填写参数提交，越界会被服务端拒绝。"
      />

      <p v-if="submitOk" class="success" role="status">{{ submitOk }}</p>
      <p v-if="submitError" class="alert" role="alert">{{ submitError }}</p>
      <PayModal
        :open="showForm && canWrite"
        title="发起自助调价"
        width="md"
        @close="showForm = false"
      >
        <PartnerRateForm :busy="busy" @submit="onSubmit" />
      </PayModal>

      <PayPageState
        v-if="!canWrite"
        state="forbidden"
        description="当前账号没有调价权限，或处于只读模式，所以只展示说明、不显示提交表单。这不是功能缺失；需要调价请联系服务商管理员开通「费率调价」权限并退出只读模式。"
      />
    </template>
  </section>
</template>

<style scoped>
.adjust {
  padding: 16px 18px 18px;
  margin-top: 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.adjust__title {
  margin: 0 0 12px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.success {
  padding: 10px 14px;
  margin: 0 0 12px;
  color: var(--up);
  font-size: var(--text-body);
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.alert {
  padding: 10px 14px;
  margin: 0 0 12px;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}
</style>
