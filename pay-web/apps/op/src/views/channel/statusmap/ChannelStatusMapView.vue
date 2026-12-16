<script setup lang="ts">
import { onMounted } from 'vue'
import { useList } from '@pos-web/access'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { fetchChannels, type ChannelView } from '@/api/channel'
import { session } from '@/stores/instance'
import ChannelStatusMapPanel from '../ChannelStatusMapPanel.vue'

/**
 * P-OP-01 状态映射（独立页面）。
 *
 * 从 `ChannelsView.vue` 的 `?tab=status-map` 视图拆出。
 * 回答"渠道返回的原始码在平台侧算哪个状态、能不能重试" ——
 * 这正是列表页状态列 `ENABLED/DISABLED` 与字典 `ONLINE/OFFLINE/MAINTAIN`
 * 不一致时该查的地方，所以单独成页比藏在页签里更有用。
 */
const auth = session().auth
const canRead = auth.can('channel.statusmap.read')

const { rows, status, errorMessage, load } = useList<ChannelView>(fetchChannels)

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <CrudPage
    title="状态映射"
    description="渠道返回的原始状态码在平台侧算哪个状态、能不能重试。列表页状态列看不懂时，先来这里查。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有状态映射的读取权限。该权限独立于渠道列表，请向管理员单独申请「渠道状态映射读取」。"
    />

    <template v-else>
      <PayPageState
        v-if="status === 'error'"
        state="error"
        title="渠道列表加载失败"
        :description="errorMessage"
        @retry="load"
      />
      <ChannelStatusMapPanel v-else :channels="rows" />
    </template>

    <template #band>
      <div class="map-band__item">
        <span class="map-band__label">原始码 → 平台状态</span>
        <p class="map-band__hint">
          上游渠道的返回码命名不统一（同样是成功，各渠道的原始码写法各不相同），
          映射表把它们收敛到平台的状态字典。
        </p>
      </div>
      <div class="map-band__item">
        <span class="map-band__label">可重试标记</span>
        <p class="map-band__hint">
          标记为可重试的码，查单任务会继续重试；未标记的码直接进异常池，不再重试。
        </p>
      </div>
      <div class="map-band__item">
        <span class="map-band__label">未知码的处置</span>
        <p class="map-band__hint">
          未收录的原始码按「未知」处理：进异常池人工核对，绝不默认判成失败。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.map-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.map-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.map-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
