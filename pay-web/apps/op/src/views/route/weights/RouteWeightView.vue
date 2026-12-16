<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RouteWeightPanel from '../RouteWeightPanel.vue'

/**
 * 号源权重（独立页面）。
 *
 * 从 `RouteRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RouteWeightPanel.vue`。
 * 权限码 `route.weight.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('route.weight.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="号源权重"
    description="同一个渠道下有多个号源时，靠权重决定流量怎么分。权重是相对值，不是百分比。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「号源权重」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RouteWeightPanel v-else />

    <template #band>
      <div class="route-weights-band__item">
        <span class="route-weights-band__label">权重的含义</span>
        <p class="route-weights-band__hint">权重是相对值：两个号源各 60，就是各分一半；改成 90 和 30 就是 3:1。</p>
      </div>
      <div class="route-weights-band__item">
        <span class="route-weights-band__label">权重为 0 等于摘流</span>
        <p class="route-weights-band__hint">权重设成 0 的号源不再接新交易，但不影响在途交易收敛。</p>
      </div>
      <div class="route-weights-band__item">
        <span class="route-weights-band__label">和降级的关系</span>
        <p class="route-weights-band__hint">降级中的号源会被临时降到 0 权重，恢复后回到原权重，不需要手工改。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.route-weights-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.route-weights-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.route-weights-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
