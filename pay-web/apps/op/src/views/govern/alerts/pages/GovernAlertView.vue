<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import GovernAlertPanel from '../../GovernAlertPanel.vue'

/**
 * 告警与工单（独立页面）。
 *
 * 从 `GovernView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `GovernAlertPanel.vue`。
 * 权限码 `gov.alert.read`（告警读取）。工单处理另有 `gov.ticket.read`，
 * 两者分开：只看告警的人不需要工单处理权限。
 */
const auth = session().auth
const canRead = auth.can('gov.alert.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="告警与工单"
    description="线上异常的告警与处理工单。告警负责「叫人」，工单负责「记下谁在处理、处理到哪一步」。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「告警与工单」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <GovernAlertPanel v-else />

    <template #band>
      <div class="govern-alerts-band__item">
        <span class="govern-alerts-band__label">告警要能收敛</span>
        <p class="govern-alerts-band__hint">同一根因的大量告警必须合并，否则值班会被淹没在重复消息里。</p>
      </div>
      <div class="govern-alerts-band__item">
        <span class="govern-alerts-band__label">工单要有责任人与时限</span>
        <p class="govern-alerts-band__hint">没有责任人与时限的工单等于没有工单。</p>
      </div>
      <div class="govern-alerts-band__item">
        <span class="govern-alerts-band__label">处置过程留痕</span>
        <p class="govern-alerts-band__hint">每一步处置都要留记录，事后复盘才有依据。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.govern-alerts-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.govern-alerts-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.govern-alerts-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
