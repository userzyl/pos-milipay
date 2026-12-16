<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RouteDecisionPanel from '../RouteDecisionPanel.vue'

/**
 * 决策查询（独立页面）。
 *
 * 从 `RouteRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RouteDecisionPanel.vue`。
 * 权限码 `route.decision.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('route.decision.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="决策查询"
    description="给一个支付单号，看它当时走的是哪条规则、落到哪个号源、为什么。排查路由问题的唯一入口。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「决策查询」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RouteDecisionPanel v-else />

    <template #band>
      <div class="route-decision-band__item">
        <span class="route-decision-band__label">输入什么</span>
        <p class="route-decision-band__hint">输入完整支付单号可精确查；只知道商户号时按商户筛，再按时间缩小范围。</p>
      </div>
      <div class="route-decision-band__item">
        <span class="route-decision-band__label">能查到什么</span>
        <p class="route-decision-band__hint">命中规则、候选号源、最终号源、每一步的过滤原因。</p>
      </div>
      <div class="route-decision-band__item">
        <span class="route-decision-band__label">查不到说明什么</span>
        <p class="route-decision-band__hint">查不到不代表没发生——可能超出保留期，或这笔交易还没进入路由环节。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.route-decision-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.route-decision-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.route-decision-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
