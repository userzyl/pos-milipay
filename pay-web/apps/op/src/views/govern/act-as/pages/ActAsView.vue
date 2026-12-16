<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import ActAsPanel from '../../ActAsPanel.vue'

/**
 * 代操作（独立页面）。
 *
 * 从 `GovernView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `ActAsPanel.vue`。
 * 权限码 `gov.actas.apply`（申请）或 `gov.actas.approve`（批复）——
 * 任一即视为有本页读取权：只看不批的人也要能进来看自己的申请进度。
 */
const auth = session().auth
const canRead = auth.can('gov.actas.apply')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="代操作"
    description="运维代替商户操作时使用。申请与批复两端都在场，且每一次代操作都记入审计日志。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「代操作」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <ActAsPanel v-else />

    <template #band>
      <div class="govern-act-as-band__item">
        <span class="govern-act-as-band__label">为什么需要代操作</span>
        <p class="govern-act-as-band__hint">商户不会配置时，运维需要临时进入其视角完成配置，但不能持有商户密码。</p>
      </div>
      <div class="govern-act-as-band__item">
        <span class="govern-act-as-band__label">两端都在场</span>
        <p class="govern-act-as-band__hint">申请与批复必须由不同的人完成，且有时效限制，过期自动失效。</p>
      </div>
      <div class="govern-act-as-band__item">
        <span class="govern-act-as-band__label">每次操作留痕</span>
        <p class="govern-act-as-band__hint">代操作期间的每一步都记入审计日志，操作人记为"代 XXX 操作"。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.govern-act-as-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.govern-act-as-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.govern-act-as-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
