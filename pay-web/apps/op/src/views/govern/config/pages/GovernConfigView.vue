<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import GovernConfigPanel from '../../GovernConfigPanel.vue'

/**
 * 配置与公告（独立页面）。
 *
 * 从 `GovernView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `GovernConfigPanel.vue`。
 * 权限码 `gov.config.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('gov.config.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="配置与公告"
    description="平台级参数与对外公告。参数改动影响全局，公告是对商户可见的话术。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「配置与公告」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <GovernConfigPanel v-else />

    <template #band>
      <div class="govern-config-band__item">
        <span class="govern-config-band__label">参数改动影响全局</span>
        <p class="govern-config-band__hint">平台参数（如默认结算周期、超时阈值）改动会影响所有租户，改前先确认影响面。</p>
      </div>
      <div class="govern-config-band__item">
        <span class="govern-config-band__label">公告有生效时间</span>
        <p class="govern-config-band__hint">公告可预约生效与下线，避免半夜发公告没人看。</p>
      </div>
      <div class="govern-config-band__item">
        <span class="govern-config-band__label">配置项要有版本</span>
        <p class="govern-config-band__hint">每次改动保留版本与操作人，回滚时能回到某个确定状态。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.govern-config-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.govern-config-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.govern-config-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
