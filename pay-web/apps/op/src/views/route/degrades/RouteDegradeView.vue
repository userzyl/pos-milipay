<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RouteDegradePanel from '../RouteDegradePanel.vue'

/**
 * 降级与恢复（独立页面）。
 *
 * 从 `RouteRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RouteDegradePanel.vue`。
 * 权限码 `route.degrade.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('route.degrade.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="降级与恢复"
    description="号源出问题时（成功率跌、超时、额度见底）自动或手动降级，把流量切走。这里看降级记录与恢复。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「降级与恢复」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RouteDegradePanel v-else />

    <template #band>
      <div class="route-degrades-band__item">
        <span class="route-degrades-band__label">自动降级的触发条件</span>
        <p class="route-degrades-band__hint">成功率跌破阈值、连续超时、额度不足都会触发自动降级，具体阈值按渠道配置。</p>
      </div>
      <div class="route-degrades-band__item">
        <span class="route-degrades-band__label">恢复不自动</span>
        <p class="route-degrades-band__hint">降级可以自动，但恢复必须满足观察期且成功率回到阈值以上，避免反复抖动。</p>
      </div>
      <div class="route-degrades-band__item">
        <span class="route-degrades-band__label">手工降级要写原因</span>
        <p class="route-degrades-band__hint">人工降级必须填原因，否则事后无法判断"为什么当时切走了"。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.route-degrades-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.route-degrades-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.route-degrades-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
