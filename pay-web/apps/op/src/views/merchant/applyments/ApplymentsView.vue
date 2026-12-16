<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import ApplymentsPanel from '../ApplymentsPanel.vue'

/**
 * P-OP-03 进件审核（独立页面）。
 *
 * 从 `MerchantsView.vue` 的 `?tab=applyments` 拆出（用户裁决：页内页签全部删除，
 * 功能只从侧栏进）。权限码 `merchant.applyment.read` 独立于商户列表 ——
 * 只做进件审核的岗位不需要商户列表的读取权限。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('merchant.applyment.read')
const canAdvance = auth.can('merchant.applyment.review') && !readonly
</script>

<template>
  <CrudPage
    title="进件审核"
    description="商户提交的资质与配置，人工确认后才进入开通流程。审核不通过必须写明原因，申请方可据此补件。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「进件审核」的读取权限。该权限独立于商户列表，请向管理员单独申请。"
    />
    <ApplymentsPanel v-else :can-read="canRead" :can-advance="canAdvance" />

    <template #band>
      <div class="applyments-band__item">
        <span class="applyments-band__label">审核看什么</span>
        <p class="applyments-band__hint">
          营业执照与法人一致、经营类目未禁入、结算账户是商户本户。三项任一不符都要退回。
        </p>
      </div>
      <div class="applyments-band__item">
        <span class="applyments-band__label">驳回要写原因</span>
        <p class="applyments-band__hint">
          驳回原因会展示给申请方，是补件的唯一依据；含糊的驳回会导致反复提交。
        </p>
      </div>
      <div class="applyments-band__item">
        <span class="applyments-band__label">通过 ≠ 能收款</span>
        <p class="applyments-band__hint">
          审核通过只是允许开通；还要配号源、渠道能力与费率，商户才能真正收款。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.applyments-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.applyments-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.applyments-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
