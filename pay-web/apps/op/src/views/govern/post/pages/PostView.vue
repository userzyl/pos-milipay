<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import PostPanel from '../../PostPanel.vue'

/** P-OP-11 岗位（独立页面）。从 `GovernView.vue` 的页签视图拆出。 */
const auth = session().auth
const canRead = auth.can('sys.post.read')
</script>

<template>
  <CrudPage
    title="岗位"
    description="岗位是职责的抽象。同一岗位的人默认拿到同一组角色，调岗即调权限。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「岗位」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <PostPanel v-else />

    <template #band>
      <div class="post-band__item">
        <span class="post-band__label">岗位与角色的关系</span>
        <p class="post-band__hint">
          岗位是对人的分类，角色是对权限的集合。通常一个岗位绑一组角色，但可以单独覆盖。
        </p>
      </div>
      <div class="post-band__item">
        <span class="post-band__label">岗位的数量控制</span>
        <p class="post-band__hint">
          岗位过多会让"谁该有什么权限"变得说不清；建议按职责划分，不超过组织架构的粒度。
        </p>
      </div>
      <div class="post-band__item">
        <span class="post-band__label">岗位调整的生效</span>
        <p class="post-band__hint">
          调整岗位本身不立即改权限，需同步调整该岗位绑定的角色，或重新分配人员。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.post-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.post-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.post-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
