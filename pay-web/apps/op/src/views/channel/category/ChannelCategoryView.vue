<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import ChannelCategoryPanel from '../ChannelCategoryPanel.vue'

/**
 * P-OP-01 行业类目（独立页面）。
 *
 * 从 `ChannelsView.vue` 的 `?tab=category` 视图拆出。类目页不依赖渠道列表
 * （它是全平台字典），因此本页不取 `fetchChannels` —— 这是"每个页面有自己的
 * 数据依赖"的直接体现，也是拆页相对"一个父组件取数给 5 个子视图"的收益点。
 *
 * 权限码 `channel.category.read` 独立裁剪。
 */
const auth = session().auth
const canRead = auth.can('channel.category.read')

onMounted(() => {
  /* 类目面板自己取数，本页只做壳与权限判定 */
})
</script>

<template>
  <CrudPage
    title="行业类目"
    description="每个行业类目的费率上下限与日限额，以及监管禁入名单。禁入类目在进件时会被直接拒绝。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有行业类目的读取权限。该权限独立于渠道列表，请向管理员单独申请「渠道类目读取」。"
    />
    <ChannelCategoryPanel v-else />

    <template #band>
      <div class="cat-band__item">
        <span class="cat-band__label">费率区间</span>
        <p class="cat-band__hint">
          下限与上限同时约束商户进件时的费率；超出区间的进件会被拒绝，不允许"先建后改"。
        </p>
      </div>
      <div class="cat-band__item">
        <span class="cat-band__label">禁入类目</span>
        <p class="cat-band__hint">
          监管明确禁入的类目标记为禁入，进件时直接拒绝，不进入人工审核环节。
        </p>
      </div>
      <div class="cat-band__item">
        <span class="cat-band__label">父子类目</span>
        <p class="cat-band__hint">子类目继承父类目的约束；修改父类目不会覆盖已单独设置过的子类目。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.cat-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cat-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.cat-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
