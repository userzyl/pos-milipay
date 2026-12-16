<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import SettleAccountPanel from '../SettleAccountPanel.vue'

/**
 * P-OP-29 账户与流水（独立页面）。
 *
 * 从 `PayoutsView.vue` 的 `?tab=account` 拆出。权限码
 * `finance.settlement.balanceread` / `flowread` 独立于划付 ——
 * 只查余额的财务岗不需要划付权限。
 */
const auth = session().auth
const canRead =
  auth.can('finance.settlement.balanceread') || auth.can('finance.settlement.flowread')
</script>

<template>
  <CrudPage
    title="账户与流水"
    description="余额为什么是这个数、每一分钱从哪来。可用、冻结、在途三部分分开看，只有「可用」能划走。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有账户余额或流水的读取权限。该权限独立于划付，请向管理员单独申请。"
    />
    <SettleAccountPanel v-else />

    <template #band>
      <div class="acc-band__item">
        <span class="acc-band__label">余额三视图</span>
        <p class="acc-band__hint">
          可用、冻结、在途分开看。只有「可用」能划走；冻结与在途动不了。
        </p>
      </div>
      <div class="acc-band__item">
        <span class="acc-band__label">每笔变动都有来源</span>
        <p class="acc-band__hint">
          每笔变动都对应一条流水，流水里写明来源单据号。找不到来源的变动是资损信号。
        </p>
      </div>
      <div class="acc-band__item">
        <span class="acc-band__label">不重复的账</span>
        <p class="acc-band__hint">
          余额变动与结算单、划付单一一对应，任何一侧缺失都说明流程断了。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.acc-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.acc-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.acc-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
