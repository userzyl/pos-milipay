<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { PayPageState, PayDrawer, PayStatStrip, PayTabs, type PayStatItem, type PayTabItem } from '@pos-web/ui'
import { fetchChannels, type ChannelView } from '@/api/channel'
import { describeRequestError } from '@pos-web/shared'
import { fetchChannelAdminList, type ChannelAdminView } from '@/api/channel-edit'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'
import ChannelListPanel from './ChannelListPanel.vue'
import ChannelCapabilityPanel from './ChannelCapabilityPanel.vue'
import ChannelCategoryPanel from './ChannelCategoryPanel.vue'
import ChannelStatusMapPanel from './ChannelStatusMapPanel.vue'
import ChannelWindowPanel from './ChannelWindowPanel.vue'
import ChannelCreateForm from './edit/ChannelCreateForm.vue'
import ChannelEditForm from './edit/ChannelEditForm.vue'

/** P-OP-01 渠道中心：列表 / 渠道建档（新建+编辑同页）/ 能力矩阵 / 类目 / 状态映射 / 维护窗口。 */
const auth = session().auth
const readonly = auth.readonly === true
const canReadChannel = auth.can('channel.channel.read')
const canStatusChannel = auth.can('channel.channel.status') && !readonly

const { rows, status, errorMessage, load } = useList<ChannelView>(fetchChannels)
const notify = ref('')

type TabKey = 'list' | 'capability' | 'category' | 'statusmap' | 'window'

interface TabDef {
  readonly key: TabKey
  readonly label: string
  readonly code: string
}

const TAB_DEFS: readonly TabDef[] = [
  { key: 'list', label: '渠道列表', code: 'channel.channel.read' },
  { key: 'capability', label: '能力矩阵', code: 'channel.capability.read' },
  { key: 'category', label: '行业类目', code: 'channel.category.read' },
  { key: 'statusmap', label: '状态映射', code: 'channel.statusmap.read' },
  { key: 'window', label: '维护窗口', code: 'channel.maintenance.read' }
]

const tabs = computed<readonly TabDef[]>(() => TAB_DEFS.filter((tab) => auth.can(tab.code)))
const tabItems = computed<readonly PayTabItem[]>(() =>
  tabs.value.map((tab) => ({ key: tab.key, label: tab.label }))
)
const activeTab = ref<TabKey>(tabs.value[0]?.key ?? 'list')

/** 渠道新建/编辑统一走右侧抽屉（标准 CRUD：列表页 + 表单抽屉），不再占用页签。 */
const drawerOpen = ref(false)
const drawerMode = ref<'create' | 'edit'>('create')
const editRows = ref<readonly ChannelAdminView[]>([])
const editLoading = ref(false)
const editError = ref('')
const editNotice = ref('')
const editInitialCode = ref('')

const drawerTitle = computed(() =>
  drawerMode.value === 'create' ? '新建渠道' : '编辑渠道'
)

function ensureEditRows(): void {
  if (editRows.value.length === 0 && !editLoading.value) {
    void loadEditRows()
  }
}

function openCreate(): void {
  drawerMode.value = 'create'
  editInitialCode.value = ''
  drawerOpen.value = true
  ensureEditRows()
}

function openRowEdit(channelCode: string): void {
  drawerMode.value = 'edit'
  editInitialCode.value = channelCode
  drawerOpen.value = true
  ensureEditRows()
}

function closeDrawer(): void {
  drawerOpen.value = false
}

async function loadEditRows(): Promise<void> {
  editLoading.value = true
  editError.value = ''
  try {
    editRows.value = await fetchChannelAdminList()
  } catch (caught) {
    editError.value = describeRequestError(caught)
  } finally {
    editLoading.value = false
  }
}

function onEditDone(message: string): void {
  editNotice.value = message
  drawerOpen.value = false
  void loadEditRows()
  void load()
}

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const online = all.filter((row) => row.status === 'ONLINE').length
  const maintain = all.filter((row) => row.status === 'MAINTAIN').length
  return [
    { label: '渠道总数', value: String(all.length), unit: '个' },
    { label: '在线', value: String(online), unit: '个', tone: 'up' },
    {
      label: '维护中',
      value: String(maintain),
      unit: '个',
      tone: maintain > 0 ? 'warn' : 'neutral'
    },
    { label: '离线', value: String(all.length - online - maintain), unit: '个' }
  ]
})

function reload(): void {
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
        <h1 class="page__title">渠道中心</h1>
        <p class="page__hint">
          渠道、能力矩阵、行业类目、状态映射、维护窗口五处一处看全；无权限的页签不显示。
        </p>
      </div>
      <ExportButton
        v-if="activeTab === 'list'"
        path="/v1/admin/channel/export"
        permission="channel.channel.export"
        export-type="渠道"
        label="导出渠道"
      />
      <button
        v-if="activeTab === 'list' && auth.can('channel.channel.create') && !readonly"
        type="button"
        class="button"
        @click="openCreate"
      >
        新建渠道
      </button>
    </header>

    <PayStatStrip :items="stats" label="渠道概览" />

    <p v-if="notify" class="page__info">{{ notify }}</p>

    <template v-if="tabs.length === 0">
      <PayPageState state="forbidden" description="当前账号没有渠道中心的读取权限" />
    </template>

    <PayTabs
      v-else-if="tabs.length > 1"
      v-model="activeTab"
      :items="tabItems"
      label="渠道中心页签"
    />

    <ChannelListPanel
      v-if="activeTab === 'list' && auth.can('channel.channel.read')"
      :rows="rows"
      :status="status"
      :error-message="errorMessage"
      @refresh="reload"
      @notify="notify = $event"
      @edit="openRowEdit"
    />
    <ChannelCapabilityPanel
      v-else-if="activeTab === 'capability' && auth.can('channel.capability.read')"
      :channels="rows"
    />
    <ChannelCategoryPanel
      v-else-if="activeTab === 'category' && auth.can('channel.category.read')"
    />
    <ChannelStatusMapPanel
      v-else-if="activeTab === 'statusmap' && auth.can('channel.statusmap.read')"
      :channels="rows"
    />
    <ChannelWindowPanel
      v-else-if="activeTab === 'window' && auth.can('channel.maintenance.read')"
      :channels="rows"
    />

    <PayDrawer
      :open="drawerOpen"
      :title="drawerTitle"
      subtitle="建档不等于能收款：新建即「已下线」，需完成协议、号源、上线四要素与场景回执。"
      width="lg"
      @close="closeDrawer"
    >
      <p v-if="editNotice" class="page__info" role="status">{{ editNotice }}</p>
      <PayPageState
        v-if="editLoading"
        state="loading"
        title="加载中"
        description="正在读取已有渠道档案，用于编码查重与编辑选择。"
      />
      <PayPageState
        v-else-if="editError"
        state="error"
        title="渠道档案加载失败"
        :description="editError"
        @retry="loadEditRows"
      />
      <ChannelCreateForm
        v-else-if="drawerMode === 'create'"
        :channels="editRows"
        :readonly="readonly"
        @done="onEditDone"
      />
      <ChannelEditForm
        v-else
        :channels="editRows"
        :readonly="readonly"
        :can-read="canReadChannel"
        :can-status="canStatusChannel"
        :initial-code="editInitialCode"
        @done="onEditDone"
      />
    </PayDrawer>
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  gap: 16px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 8px;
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
