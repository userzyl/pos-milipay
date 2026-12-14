<script setup lang="ts">
import { computed } from 'vue'
import { formatMoney } from '@pos-web/shared'
import type { PartnerSpView } from '@/api/partner'
import UnopenedCard from './UnopenedCard.vue'

/**
 * 子页三：保证金（08 §2.2 ②）。
 *
 * 只有“应缴”是本服务商档案里的真实字段（tenant.sp_profile.guarantee_amount，单位分）；
 * 实缴、可用、冻结、抵扣、退还都要独立流水，当前无接口，按未开通如实标注。
 */
const props = defineProps<{ profile: PartnerSpView }>()

const due = computed(() =>
  props.profile.guarantee_amount > 0
    ? formatMoney({ amountFen: props.profile.guarantee_amount })
    : '未设置应缴'
)
</script>

<template>
  <div class="deposit">
    <section class="amounts">
      <article class="amount">
        <span>应缴</span>
        <strong class="tabular">{{ due }}</strong>
        <small>来自服务商档案，单位分转元</small>
      </article>
      <article class="amount is-muted">
        <span>实缴</span>
        <strong>—</strong>
        <small>无缴纳流水接口</small>
      </article>
      <article class="amount is-muted">
        <span>可用 / 冻结</span>
        <strong>—</strong>
        <small>无保证金账户接口</small>
      </article>
    </section>

    <UnopenedCard
      title="缴纳与退还"
      missing="保证金缴纳、抵扣、退还（申请→审核→打款）三组接口"
      impact="服务商只能看到应缴，查不到自己交了多少、被抵扣多少、退款到哪一步"
      next="由平台补 /v1/partner/deposit 系列契约后再接入；在此之前缴纳凭证走工单，附银行回单"
    />
  </div>
</template>

<style scoped>
.deposit {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.amounts {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
}

.amount {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 16px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.amount span {
  color: var(--ink-3);
  font-size: 12px;
}

.amount strong {
  color: var(--ink-1);
  font-size: 20px;
  font-weight: 650;
}

.amount small {
  color: var(--ink-3);
  font-size: 11px;
}

.amount.is-muted strong {
  color: var(--ink-3);
}
</style>
