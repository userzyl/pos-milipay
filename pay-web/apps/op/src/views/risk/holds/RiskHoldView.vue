<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RiskHoldPanel from '../RiskHoldPanel.vue'

/**
 * 司法保全（独立页面）。
 *
 * 从 `RiskRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RiskHoldPanel.vue`。
 * 权限码 `risk.hold.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('risk.hold.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="司法保全"
    description="法院或监管来函要求冻结特定主体或金额。这是外部强制动作，与平台主动处置不是同一条流程。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「司法保全」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RiskHoldPanel v-else />

    <template #band>
      <div class="risk-holds-band__item">
        <span class="risk-holds-band__label">由外部来函触发</span>
        <p class="risk-holds-band__hint">必须有正式来函才可发起，来函编号与承办人必填。</p>
      </div>
      <div class="risk-holds-band__item">
        <span class="risk-holds-band__label">权限点独立</span>
        <p class="risk-holds-band__hint">发起与解除需要单独授权，不能与常规风险处置混用同一个权限码。</p>
      </div>
      <div class="risk-holds-band__item">
        <span class="risk-holds-band__label">解除也要凭来函</span>
        <p class="risk-holds-band__hint">解除保全同样需要来函依据，不允许平台单方面解除。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.risk-holds-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.risk-holds-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.risk-holds-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
