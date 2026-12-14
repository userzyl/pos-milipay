<script setup lang="ts">
import { describeRequestError } from '@pos-web/shared'
import { computed, onMounted, ref } from 'vue'
import { PayPageState, PayTabs, type PayTabItem } from '@pos-web/ui'
import { fetchChannelAdminList, type ChannelAdminView } from '@/api/channel-edit'
import { session } from '@/stores/instance'
import ChannelCreateForm from './edit/ChannelCreateForm.vue'
import ChannelEditForm from './edit/ChannelEditForm.vue'

/**
 * P-OP-17 渠道新建与编辑（需求 §4.10.1，AUD-13）。
 *
 * 两个页签 = 两个动作（建档 / 改档），不是两张页面：
 * 同一实体、同一数据源、无需独立权限码；新建与编辑的**不可改字段集不同**，
 * 所以表单必须分开，不能用一个"万能表单"按状态切换 disabled——
 * 那会让运营看不出"这个字段是权限不够改不了，还是业务上就不允许改"。
 *
 * 一句话反复出现：**建档 ≠ 能收款**。新建即 `OFFLINE`，不进路由候选集；
 * 要能收款还必须依次完成「通道商协议登记 → 新建号源 → 上线四要素 → 场景回执」。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('channel.channel.create')
const canReadChannel = auth.can('channel.channel.read')

type TabKey = 'create' | 'edit'
const tabs = computed<readonly PayTabItem[]>(() => [
  { key: 'create', label: '新建渠道' },
  { key: 'edit', label: '编辑渠道' }
])
const activeTab = ref<TabKey>('create')

const loading = ref(true)
const errorMessage = ref('')
const notice = ref('')
const channels = ref<readonly ChannelAdminView[]>([])

async function load(): Promise<void> {
  loading.value = true
  errorMessage.value = ''
  try {
    channels.value = await fetchChannelAdminList()
  } catch (caught) {
    errorMessage.value = describeError(caught)
  } finally {
    loading.value = false
  }
}

const describeError = describeRequestError

function onDone(message: string): void {
  notice.value = message
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">渠道新建与编辑</h1>
        <p class="page__hint">
          建档<strong>不等于</strong>能收款：新建即「已下线」，不进路由候选集。要能收款还需完成
          「通道商协议登记 → 新建号源 → 上线四要素 → 场景回执」四步。
        </p>
      </div>
    </header>

    <PayPageState
      v-if="!canPage"
      state="forbidden"
      title="没有新建或编辑渠道的权限"
      description="当前账号缺少「渠道新建」权限。渠道编码会写进历史交易与对账文件，因此该权限只授予平台渠道运营岗；如需建档，请联系平台渠道运营提交工单。"
    />

    <template v-else>
      <p v-if="readonly" class="readonly-bar" role="status">
        只读浏览：当前会话无写权限。可以查看渠道档案与不可改字段清单，新建与编辑已关闭。
      </p>

      <PayTabs v-model="activeTab" :items="tabs" label="渠道建档动作" />

      <PayPageState
        v-if="loading"
        state="loading"
        title="加载中"
        description="正在读取已有渠道档案，用于编码查重与编辑选择。"
      />

      <PayPageState
        v-else-if="errorMessage"
        state="error"
        title="渠道档案加载失败"
        :description="errorMessage"
        @retry="load"
      />

      <template v-else>
        <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

        <ChannelCreateForm
          v-if="activeTab === 'create'"
          :channels="channels"
          :readonly="readonly"
          @done="onDone"
        />
        <ChannelEditForm
          v-else
          :channels="channels"
          :readonly="readonly"
          :can-read="canReadChannel"
          @done="onDone"
        />
      </template>
    </template>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: var(--space-4);
}

.page__header strong {
  color: var(--ink-2);
  font-weight: 600;
}

.readonly-bar {
  padding: var(--space-2) var(--space-3);
  margin: 0 0 var(--space-4);
  color: var(--warn);
  font-size: var(--text-body);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}
/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */
@keyframes glass-rise {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.glass-page.page-enter {
  animation: glass-rise var(--dur-base, 420ms) var(--ease-out, cubic-bezier(0.22, 0.61, 0.36, 1))
    both;
}

.glass-page :deep(.pay-stat-strip),
.glass-page :deep(.pay-query-form),
.glass-page :deep(.pay-data-table),
.glass-page :deep(.pay-tabs),
.glass-page :deep(.pay-detail-panel),
.glass-page :deep(.pay-page-state),
.glass-page :deep(.form-grid),
.glass-page :deep(.block),
.glass-page :deep(.card) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

.glass-page .page__title,
.glass-page :deep(.pane__title),
.glass-page :deep(.block__title),
.glass-page :deep(.card__title) {
  background: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  background-clip: text;
  color: transparent;
  -webkit-background-clip: text;
}

.glass-page :deep(.pay-stat-strip__item.is-lead) {
  background: var(--brand-gradient-soft, var(--accent-soft));
}

.glass-page :deep(.pay-data-table__table th) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.1));
  backdrop-filter: blur(10px);
}

.glass-page :deep(.pay-data-table__table td) {
  background: transparent;
}

.glass-page :deep(.pay-data-table__table tbody tr:hover td) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
}

.glass-page :deep(.pay-query-form__submit),
.glass-page :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  border-color: transparent;
}

.glass-page :deep(.pay-query-form__submit:hover:not(:disabled)),
.glass-page
  :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid):hover:not(:disabled)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  box-shadow: 0 8px 22px var(--accent-soft, rgba(58, 49, 184, 0.22));
  filter: brightness(1.06);
}

.glass-page :deep(.pay-stat-strip) {
  transition:
    transform var(--dur-base, 240ms) var(--ease-out, ease),
    box-shadow var(--dur-base, 240ms) var(--ease-out, ease);
}

.glass-page :deep(.pay-stat-strip:hover) {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */
.glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
  animation: glass-rise var(--dur-base, 360ms) var(--ease-out, ease) both;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(1)) {
  animation-delay: 30ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(2)) {
  animation-delay: 60ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(3)) {
  animation-delay: 90ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(4)) {
  animation-delay: 120ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(5)) {
  animation-delay: 150ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(6)) {
  animation-delay: 180ms;
}

@media (width <= 720px) {
  .glass-page :deep(.pay-stat-strip) {
    grid-template-columns: 1fr;
  }

  .glass-page :deep(.pay-stat-strip__item + .pay-stat-strip__item)::before {
    display: none;
  }

  .glass-page :deep(.pay-query-form) {
    flex-direction: column;
    align-items: stretch;
  }
}

@media (prefers-reduced-motion: reduce) {
  .glass-page.page-enter,
  .glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
    animation: none;
  }

  .glass-page :deep(.pay-stat-strip) {
    transition: none;
  }
}
/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */
.glass-page :deep(.create),
.glass-page :deep(.form),
.glass-page :deep(.stepbar) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */
.glass-page :deep(.pay-drawer__panel) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
  border-left: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  box-shadow: var(--glass-shadow, 0 24px 60px rgba(15, 23, 42, 0.2));
  backdrop-filter: blur(22px) saturate(1.2);
}

.glass-page :deep(.pay-drawer__scrim) {
  background: var(--scrim, rgba(5, 9, 20, 0.42));
  backdrop-filter: blur(4px);
}

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */
.glass-page :deep(.pay-query-form:focus-within) {
  border-color: var(--glass-border, rgba(255, 255, 255, 0.28));
  box-shadow:
    var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14)),
    0 0 0 3px var(--accent-soft, rgba(58, 49, 184, 0.18));
}

@media (width <= 720px) {
  .glass-page .page__header {
    flex-direction: column;
  }

  .glass-page .page__actions,
  .glass-page .page__header-actions {
    align-items: flex-start;
    justify-content: flex-start;
    width: 100%;
  }
}

</style>
