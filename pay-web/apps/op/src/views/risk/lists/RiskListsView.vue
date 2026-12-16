<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RiskListsPanel from '../RiskListsPanel.vue'

/**
 * 名单库（独立页面）。
 *
 * 从 `RiskRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RiskListsPanel.vue`。
 * 权限码 `risk.list.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('risk.list.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="名单库"
    description="名单是「这个主体不做」。黑名单直接拒绝，白名单免检，灰名单人工审核——与规则是两套独立机制。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「名单库」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RiskListsPanel v-else />

    <template #band>
      <div class="risk-lists-band__item">
        <span class="risk-lists-band__label">名单与规则的分工</span>
        <p class="risk-lists-band__hint">名单管"谁"，规则管"什么动作"。两者独立授权、独立留痕，不能互相替代。</p>
      </div>
      <div class="risk-lists-band__item">
        <span class="risk-lists-band__label">名单的生效是即时的</span>
        <p class="risk-lists-band__hint">加入黑名单后下一笔交易就会被拒，不需要等发布。</p>
      </div>
      <div class="risk-lists-band__item">
        <span class="risk-lists-band__label">移出名单要审批</span>
        <p class="risk-lists-band__hint">移出比加入更敏感，需审批并留档，防止被用来给违规主体放行。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.risk-lists-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.risk-lists-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.risk-lists-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
