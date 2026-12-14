<script setup lang="ts">
/**
 * 注销说明与证明输入（`DmDeactivatePanel` 子组件）。
 *
 * 注销比停用严：停用允许带在途 + 兜底，注销必须过六道闸门。
 * 另一半是这条最容易被绕过的规则：**平台无权代商户撤销其自有商户号**——
 * 平台侧只解除技术服务绑定与应用授权，渠道侧解约由商户自行办理并回传证明。
 * 所以"解约证明"是必填项，不是附件。
 */
const reason = defineModel<string>('reason', { required: true })
const proof = defineModel<string>('proof', { required: true })
</script>

<template>
  <div>
    <section class="block">
      <h3 class="block__title">注销：比停用严，且不可逆</h3>
      <p class="block__note">
        注销须过<strong>六道闸门</strong>（无未收敛支付 / 退款 / 分账 / 分润、无司法保全与未结争议、
        无未结财务事项）。有在途可以带兜底走停用，注销不行。
      </p>
      <p class="block__note">
        平台<strong>无权代商户撤销其自有商户号</strong>：平台侧只解除技术服务绑定与应用授权，
        渠道侧解约由商户自行办理并回传证明。未填证明不放行。
      </p>
    </section>

    <label class="field">
      <span>渠道侧解约证明（回执号 / 工单号 / 截图编号）</span>
      <input v-model="proof" placeholder="由商户在渠道侧办理后回传" />
    </label>
    <label class="field">
      <span>注销原因</span>
      <textarea v-model="reason" placeholder="如：商户终止合作，已在渠道侧解约" />
    </label>

    <p class="block__note">
      注销后历史交易与结算记录保留以供追溯，且<strong>不存在「注销但保留未完义务」的状态</strong>。
    </p>
  </div>
</template>

<style scoped>
.block {
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--panel-2);
  border-radius: var(--radius-md);
}

.block__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label-sm);
  letter-spacing: 0.06em;
}

.block__note {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}

.block__note strong {
  color: var(--warn);
}

.field + .field {
  margin-top: var(--space-3);
}
</style>
