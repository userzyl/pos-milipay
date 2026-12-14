<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { describeRequestError, formatFen } from '@pos-web/shared'
import { PayPageState, PayStatStrip, PayTabs, type PayStatItem, type PayTabItem } from '@pos-web/ui'
import {
  fetchAllocationSourceOverview,
  fetchAllocationsByMerchant,
  groupAllocationsByMerchant,
  type AllocationByMerchant,
  type AllocationBySource,
  type AllocationRow
} from '@/api/allocation'
import { session } from '@/stores/instance'
import AllocationSourcePanel from './allocation/AllocationSourcePanel.vue'
import AllocationMerchantPanel from './allocation/AllocationMerchantPanel.vue'
import AllocationPoolPanel from './allocation/AllocationPoolPanel.vue'

/**
 * OP-A3 号源分配视图（需求 §4.10.4，P-OP-19）。
 *
 * 三个页签 = 三个视角，不是三张页面：
 * T1 按号源看「服务哪些商户、分配了多少额度」；
 * T2 按商户看「走了哪些号源、各占多少」（tenant_id 必填，取会话上下文或用户指定）；
 * T3 机动池看「还能分配给谁」并承担分配/回收。
 *
 * 已删除 CONSISTENCY：后端全 Java 库无对应端点。分配关系也不返回在途字段，
 * 回收时由服务端校验并把 blocked_reason 原样回传，界面不伪造在途金额。
 */
const auth = session().auth
const readonly = auth.readonly === true

type TabKey = 'source' | 'merchant' | 'pool'
const TAB_DEFS: readonly { key: TabKey; label: string; code: string }[] = [
  { key: 'source', label: '按号源', code: 'channel.source.read' },
  { key: 'merchant', label: '按商户', code: 'channel.source.read' },
  { key: 'pool', label: '机动池与回收', code: 'channel.capacity.reserve' }
]

const tabs = computed(() => TAB_DEFS.filter((tab) => auth.can(tab.code)))
const tabItems = computed<readonly PayTabItem[]>(() =>
  tabs.value.map((tab) => ({ key: tab.key, label: tab.label }))
)
const activeTab = ref<TabKey>(tabs.value[0]?.key ?? 'source')

const loading = ref(true)
const errorMessage = ref('')
const bySource = ref<readonly AllocationBySource[]>([])
const byMerchant = ref<readonly AllocationByMerchant[]>([])
const rows = ref<readonly AllocationRow[]>([])
const merchantTenantId = ref(auth.identity?.tenantId ?? '')
const merchantLoading = ref(false)
const merchantError = ref('')

/**
 * 是否已有可用数据：决定刷新时「整页骨架」还是「保留旧数据」。
 * 首次进入才用整页骨架；切换筛选/刷新保留旧数据并只给轻量进度指示——
 * 分配成功后会触发刷新，若卸载子面板，刚显示的额度变化会立刻消失。
 */
const hasData = computed(() => bySource.value.length > 0)
const showFullLoading = computed(() => loading.value && !hasData.value)

const stats = computed<readonly PayStatItem[]>(() => {
  const pools = bySource.value
  const totalQuota = pools.reduce((sum, row) => sum + row.total_quota_fen, 0)
  const totalAllocated = pools.reduce((sum, row) => sum + row.allocated_fen, 0)
  const totalReserve = pools.reduce((sum, row) => sum + row.reserve_fen, 0)
  const totalRemaining = pools.reduce((sum, row) => sum + row.remaining_fen, 0)
  return [
    {
      label: '号源额度合计',
      value: totalQuota === 0 ? '—' : formatFen(totalQuota),
      unit: '元',
      hint: '号源额度是渠道给的硬顶，不留机动就无法接新商户'
    },
    {
      label: '已分配',
      value: formatFen(totalAllocated),
      unit: '元',
      hint: '后端只统计 ACTIVE 分配关系的额度之和'
    },
    {
      label: '机动池',
      value: formatFen(totalReserve),
      unit: '元',
      hint: '按号源配置比例由服务端下发，出厂默认 10%，不可分配'
    },
    {
      label: '剩余可分配',
      value: formatFen(totalRemaining),
      unit: '元',
      tone: totalRemaining === 0 ? 'down' : 'up',
      hint:
        totalRemaining === 0
          ? '全部号源均已用满，新商户进件会失败'
          : '服务端口径：可分配额度 − 已分配额度'
    }
  ]
})

async function loadMerchant(): Promise<void> {
  merchantLoading.value = true
  merchantError.value = ''
  try {
    const tenantId = merchantTenantId.value.trim()
    byMerchant.value = tenantId
      ? groupAllocationsByMerchant(await fetchAllocationsByMerchant(tenantId))
      : []
  } catch (caught) {
    byMerchant.value = []
    merchantError.value = describeRequestError(caught)
  } finally {
    merchantLoading.value = false
  }
}

function onMerchantTenantChange(next: string): void {
  merchantTenantId.value = next
  void loadMerchant()
}

async function load(): Promise<void> {
  loading.value = true
  errorMessage.value = ''
  try {
    const [overview, merchantRows] = await Promise.all([
      fetchAllocationSourceOverview(),
      merchantTenantId.value.trim()
        ? fetchAllocationsByMerchant(merchantTenantId.value.trim())
        : Promise.resolve([])
    ])
    bySource.value = overview.sources
    rows.value = overview.rows
    byMerchant.value = groupAllocationsByMerchant(merchantRows)
    merchantError.value = ''
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="alloc__header">
      <div>
        <h1 class="page__title">号源分配视图</h1>
        <p class="page__hint">
          分配是<strong>授权关系</strong>，不是字段拷贝。额度与机动比例由服务端下发；
          <strong>在途交易由服务端在回收时校验</strong>，分配关系本身不提供在途金额字段。
        </p>
      </div>
    </header>

    <PayPageState
      v-if="tabs.length === 0"
      state="forbidden"
      title="没有访问号源分配的权限"
      description="当前账号缺少「号源读取」或「额度预留」权限。分配关系含商户名单，仅平台运营与对应服务商管理员可查。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="分配概览" />

      <PayPageState
        v-if="showFullLoading"
        state="loading"
        title="加载中"
        description="正在读取号源额度与分配关系。"
      />

      <PayPageState
        v-else-if="errorMessage"
        state="error"
        title="分配数据加载失败"
        :description="errorMessage"
        @retry="load"
      />

      <template v-else>
        <p v-if="loading" class="alloc__refreshing" role="status">正在刷新分配数据…</p>
        <PayTabs
          v-if="tabs.length > 1"
          v-model="activeTab"
          :items="tabItems"
          label="分配视角"
        />

        <AllocationSourcePanel
          v-if="activeTab === 'source'"
          :rows="bySource"
          :detail-rows="rows"
          :readonly="readonly"
          @refresh="load"
        />
        <AllocationMerchantPanel
          v-else-if="activeTab === 'merchant'"
          :rows="byMerchant"
          :tenant-id="merchantTenantId"
          :loading="merchantLoading"
          :error="merchantError"
          @change="onMerchantTenantChange"
          @retry="loadMerchant"
        />
        <AllocationPoolPanel
          v-else-if="activeTab === 'pool'"
          :rows="bySource"
          :detail-rows="rows"
          :readonly="readonly"
          @refresh="load"
        />
      </template>
    </template>
  </section>
</template>

<style scoped>
.alloc__header {
  margin-bottom: var(--space-4);
}

.alloc__header strong {
  color: var(--ink-2);
  font-weight: 600;
}

.alloc__refreshing {
  margin: 0 0 var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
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
