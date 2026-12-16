<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import SettlePayoutPanel from '../SettlePayoutPanel.vue'

/**
 * P-OP-29 划付指令（独立页面）。
 *
 * 从 `PayoutsView.vue` 的 2 个页签拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 划付与账户原本同页的理由是"余额变化的主因是划付"，那条理由是**信息相邻性**，
 * 现在用面包屑与次级内容带上的互链来满足，不需要共享一个 URL 靠页签切。
 *
 * 权限码 `finance.payout.read` 独立 —— 只做划付的岗位不需要账户余额权限。
 */
const auth = session().auth
const canRead = auth.can('finance.payout.read')
</script>

<template>
  <CrudPage
    title="划付指令"
    description="钱怎么出去。划付双人复核，不设金额阈值；提交后需另一自然人确认才会打款。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有划付的读取权限。该权限独立于账户余额，请向管理员单独申请。"
    />
    <SettlePayoutPanel v-else />

    <template #band>
      <div class="payout-band__item">
        <span class="payout-band__label">双人复核，无金额阈值</span>
        <p class="payout-band__hint">
          划付不设"超过多少才需要复核"——任何一笔都要第二个人确认，避免阈值被拆单绕过。
        </p>
      </div>
      <div class="payout-band__item">
        <span class="payout-band__label">余额为什么少了</span>
        <p class="payout-band__hint">
          余额变化的主因就是划付。想知道"钱去哪了"，去「账户与流水」按时间对照。
        </p>
      </div>
      <div class="payout-band__item">
        <span class="payout-band__label">只含可结算金额</span>
        <p class="payout-band__hint">
          争议冻结、在途、待对账、已挂账差异一律不进划付范围。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.payout-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.payout-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.payout-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
