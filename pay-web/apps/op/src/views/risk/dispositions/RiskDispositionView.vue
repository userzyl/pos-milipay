<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RiskDispositionPanel from '../RiskDispositionPanel.vue'

/**
 * 处置与报送（独立页面）。
 *
 * 从 `RiskRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RiskDispositionPanel.vue`。
 * 权限码 `risk.disposition.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('risk.disposition.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="处置与报送"
    description="确认风险后的动作：冻结、限额、清退，以及向监管报送。处置与报送是两件事，都要留痕。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「处置与报送」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RiskDispositionPanel v-else />

    <template #band>
      <div class="risk-dispositions-band__item">
        <span class="risk-dispositions-band__label">处置动作分级</span>
        <p class="risk-dispositions-band__hint">冻结最重（停止收款）、限额次之、加白提示最轻。按风险等级选，不要一律冻结。</p>
      </div>
      <div class="risk-dispositions-band__item">
        <span class="risk-dispositions-band__label">报送不等于处置</span>
        <p class="risk-dispositions-band__hint">报送是向监管报告，不改变业务状态；处置才是改变业务状态的动作。</p>
      </div>
      <div class="risk-dispositions-band__item">
        <span class="risk-dispositions-band__label">五动作需双人复核</span>
        <p class="risk-dispositions-band__hint">冻结、清退、扣划等资金相关处置需双人复核，单人无法完成。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.risk-dispositions-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.risk-dispositions-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.risk-dispositions-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
