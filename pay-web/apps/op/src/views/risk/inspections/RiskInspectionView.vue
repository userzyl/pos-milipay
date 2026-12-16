<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RiskInspectionPanel from '../RiskInspectionPanel.vue'

/**
 * 巡检与评级（独立页面）。
 *
 * 从 `RiskRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RiskInspectionPanel.vue`。
 * 权限码 `risk.inspection.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('risk.inspection.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="巡检与评级"
    description="定期巡检商户的经营行为并给出风险评级。评级影响后续的限额、结算周期与巡检频次。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「巡检与评级」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RiskInspectionPanel v-else />

    <template #band>
      <div class="risk-inspections-band__item">
        <span class="risk-inspections-band__label">巡检的触发</span>
        <p class="risk-inspections-band__hint">按周期自动巡检，也可针对单个商户手动发起。</p>
      </div>
      <div class="risk-inspections-band__item">
        <span class="risk-inspections-band__label">评级的用途</span>
        <p class="risk-inspections-band__hint">评级越高，限额越宽、结算越快；评级下降会同时收紧这两项。</p>
      </div>
      <div class="risk-inspections-band__item">
        <span class="risk-inspections-band__label">评级调整可申诉</span>
        <p class="risk-inspections-band__hint">商户可就评级提出申诉，申诉期内按原评级执行，不预先收紧。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.risk-inspections-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.risk-inspections-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.risk-inspections-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
