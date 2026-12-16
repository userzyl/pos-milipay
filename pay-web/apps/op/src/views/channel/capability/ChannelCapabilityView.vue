<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useList } from '@pos-web/access'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { fetchChannels, type ChannelView } from '@/api/channel'
import { session } from '@/stores/instance'
import ChannelCapabilityPanel from '../ChannelCapabilityPanel.vue'

/**
 * P-OP-01 能力矩阵（独立页面）。
 *
 * 从 `ChannelsView.vue` 的 `?tab=capability` 视图拆出：一个 URL 只承载一个功能。
 * 权限码 `channel.capability.read` 独立于渠道列表 —— 只持该码的岗位可从侧栏直达，
 * 不需要先有 `channel.channel.read`（这是旧实现"菜单门票码比页签码更窄"的缺陷修复）。
 *
 * 页面自己取渠道列表（面板需要一个渠道选择器），不与兄弟页共享组件状态；
 * 共享的是 `fetchChannels` 这一个 api 函数。
 */
const auth = session().auth
const canRead = auth.can('channel.capability.read')

const { rows, status, errorMessage, load } = useList<ChannelView>(fetchChannels)

const ready = computed(() => status.value === 'ready' || status.value === 'empty')

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <CrudPage
    title="能力矩阵"
    description="每个渠道支持哪些收款场景。商户只能用渠道支持的场景，未勾选的场景在号源开通过程中会被拒绝。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有能力矩阵的读取权限。该权限独立于渠道列表，请向管理员单独申请「渠道能力读取」。"
    />

    <template v-else>
      <PayPageState v-if="status === 'loading' && !ready" state="loading" title="加载渠道列表" />
      <PayPageState
        v-else-if="status === 'error'"
        state="error"
        title="渠道列表加载失败"
        :description="errorMessage"
        @retry="load"
      />
      <ChannelCapabilityPanel v-else :channels="rows" />
    </template>

    <template #band>
      <div class="cap-band__item">
        <span class="cap-band__label">支持 ≠ 可用</span>
        <p class="cap-band__hint">
          这里只声明"渠道能不能做这个场景"。某个号源是否真的能收该场景，还要看号源的场景权限。
        </p>
      </div>
      <div class="cap-band__item">
        <span class="cap-band__label">改动的生效范围</span>
        <p class="cap-band__hint">缩小能力不会自动下线已有号源，但新建号源时不能再选该场景。</p>
      </div>
      <div class="cap-band__item">
        <span class="cap-band__label">版本与生效时间</span>
        <p class="cap-band__hint">每次变更都记版本与生效时间，历史版本可按时间点回查。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.cap-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cap-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.cap-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
