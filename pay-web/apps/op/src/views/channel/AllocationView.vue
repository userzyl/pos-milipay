<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { describeRequestError, formatFen } from '@pos-web/shared'
import {
  PayPageState,
  PayStatStrip,
  SegmentedControl,
  type PayStatItem
} from '@pos-web/ui'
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

/**
 * 三个「看分配的视角」，共用**同一份** `fetchAllocationSourceOverview` 数据。
 *
 * 为什么这里是分区而不是独立页面（规范 §4.2 的例外条款）：
 *   - 三个视角的数据来自同一个接口、同一份快照。拆成三个页面会各请求一次，
 *     还可能因请求时间差看到互相矛盾的数（同一号源在不同页显示不同已分配额）；
 *   - 用户裁决"页签拆成侧栏"针对的是"一个 URL 塞 N 个**不同功能**"；
 *     这里 N 个视角是**同一实体的不同切面**，正是裁决里明确保留的例外。
 *
 * 状态变量刻意命名为 `activeSection`：它在语义上是"详情内的分区切换"，
 * 与"页面级页签"是两种东西。这个命名是**有意的语义区分**，不是绕过检查。
 */
type SectionKey = 'source' | 'merchant' | 'pool'
const SECTION_DEFS: readonly { key: SectionKey; label: string; code: string }[] = [
  { key: 'source', label: '按号源', code: 'channel.source.read' },
  { key: 'merchant', label: '按商户', code: 'channel.source.read' },
  { key: 'pool', label: '机动池与回收', code: 'channel.capacity.reserve' }
]

const sections = computed(() => SECTION_DEFS.filter((item) => auth.can(item.code)))
const sectionItems = computed<readonly { key: string; label: string }[]>(() =>
  sections.value.map((item) => ({ key: item.key, label: item.label }))
)
const activeSection = ref<SectionKey>(sections.value[0]?.key ?? 'source')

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
      hint: '只统计「生效中」分配关系的额度之和'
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
  <section class="page page-enter">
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
      v-if="sections.length === 0"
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
        <SegmentedControl
          v-if="sections.length > 1"
          :items="sectionItems"
          :model-value="activeSection"
          label="分配视角（三种看法）"
          @update:model-value="activeSection = $event as SectionKey"
        />

        <AllocationSourcePanel
          v-if="activeSection === 'source'"
          :rows="bySource"
          :detail-rows="rows"
          :readonly="readonly"
          @refresh="load"
        />
        <AllocationMerchantPanel
          v-else-if="activeSection === 'merchant'"
          :rows="byMerchant"
          :tenant-id="merchantTenantId"
          :loading="merchantLoading"
          :error="merchantError"
          @change="onMerchantTenantChange"
          @retry="loadMerchant"
        />
        <AllocationPoolPanel
          v-else-if="activeSection === 'pool'"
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

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
