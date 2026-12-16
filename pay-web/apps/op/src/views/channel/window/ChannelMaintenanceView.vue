<script setup lang="ts">
import { onMounted } from 'vue'
import { useList } from '@pos-web/access'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { fetchChannels, type ChannelView } from '@/api/channel'
import { session } from '@/stores/instance'
import ChannelWindowPanel from '../ChannelWindowPanel.vue'

/**
 * P-OP-01 维护窗口（独立页面）。
 *
 * 从 `ChannelsView.vue` 的 `?tab=maintain-window` 视图拆出。
 * 旧实现里"维护窗口"与"渠道列表"的内容量差 > 3 倍却挤在同一 URL，
 * 只持 `channel.maintenance.read` 的岗位必须先有渠道列表权限才能看到它——
 * 独立成页后该岗位可从侧栏直达（规范 §4.2.2 的判定理由）。
 */
const auth = session().auth
const canRead = auth.can('channel.maintenance.read')

const { rows, status, errorMessage, load } = useList<ChannelView>(fetchChannels)

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <CrudPage
    title="维护窗口"
    description="每个渠道什么时候做维护。窗口内系统会把新交易导到其他渠道，窗口外仍照常收款。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有维护窗口的读取权限。该权限独立于渠道列表，请向管理员单独申请「渠道维护窗口读取」。"
    />

    <template v-else>
      <PayPageState
        v-if="status === 'error'"
        state="error"
        title="渠道列表加载失败"
        :description="errorMessage"
        @retry="load"
      />
      <ChannelWindowPanel v-else :channels="rows" />
    </template>

    <template #band>
      <div class="win-band__item">
        <span class="win-band__label">窗口内发生了什么</span>
        <p class="win-band__hint">
          新交易被导到其他渠道；路由已决定但尚未发出的交易会重新决策一次。
        </p>
      </div>
      <div class="win-band__item">
        <span class="win-band__label">不收敛在途交易</span>
        <p class="win-band__hint">
          维护不会收敛已经在途的交易。要确保在途收敛，得先停号源、等收敛完成再进维护。
        </p>
      </div>
      <div class="win-band__item">
        <span class="win-band__label">未配置 = 随时可维护</span>
        <p class="win-band__hint">
          未配置窗口的渠道不自动导流；此时人工下线会让交易直接失败，务必谨慎。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.win-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.win-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.win-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
