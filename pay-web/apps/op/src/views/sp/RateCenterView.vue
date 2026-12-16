<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { describeRequestError } from '@pos-web/shared'
import {
  PAY_EMPTY_SCENARIO_TEXT,
  PayPageState,
  PayStatStrip,
  SegmentedControl
} from '@pos-web/ui'
import type { PayStatItem } from '@pos-web/ui'
import {
  fetchAgentProfits,
  fetchMerchantRates,
  fetchRateVersions,
  fetchSpProfits,
  type AgentProfitItem,
  type MerchantRateView,
  type RateVersion,
  type SpProfitView
} from '@/api/rate'
import { formatBp } from '@/api/rate-rules'
import { session } from '@/stores/instance'
import MerchantRatePanel from './rate/MerchantRatePanel.vue'
import SpProfitPanel from './rate/SpProfitPanel.vue'
import AgentProfitPanel from './rate/AgentProfitPanel.vue'
import RateVersionPanel from './rate/RateVersionPanel.vue'

/**
 * OP-B2 费率与分润配置中心（需求 §5.7，AUD-14）。
 *
 * 四个页签对应 §5.7.1 的四类配置对象。页签数 4 ≤ §0.3 阈值（≤6 且无需独立权限码），
 * 因此做成页内页签而非四个独立页面；但**每个页签仍按权限裁剪**，
 * 平台账号看到四个，服务商账号看到两个（无成本页签、无服务商分润页签）。
 */
const auth = session().auth

type TabKey = 'merchant' | 'sp' | 'agent' | 'version'

interface TabDef {
  readonly key: TabKey
  readonly label: string
  readonly code: string
}

const TAB_DEFS: readonly TabDef[] = [
  { key: 'merchant', label: '商户费率', code: 'rate.version.read' },
  { key: 'sp', label: '服务商分润', code: 'profit.rule.read' },
  { key: 'agent', label: '代理分润', code: 'profit.rule.read' },
  { key: 'version', label: '费率版本台账', code: 'rate.version.read' }
]

const tabs = computed<readonly TabDef[]>(() => TAB_DEFS.filter((tab) => auth.can(tab.code)))
const tabItems = computed<readonly { key: string; label: string }[]>(() => tabs.value.map((tab) => ({
  key: tab.key,
  label: tab.label
})))

/**
 * 详情分区（不是页面级页签）：商户费率 / 服务商分润 / 代理商分润 / 版本与审批
 * 是**同一套费率体系**的四个切面，共享同一份版本数据与试算上下文。
 * 拆成四页会各取一次版本，且试算结果无法跨页保留。
 * 命名为 `activeSection` 以在语义上与"页面级页签"区分开。
 */
const activeSection = ref<TabKey>(tabs.value[0]?.key ?? 'merchant')

const loading = ref(true)
const errorMessage = ref('')
const merchantRates = ref<readonly MerchantRateView[]>([])
const spProfits = ref<readonly SpProfitView[]>([])
const agentProfits = ref<readonly AgentProfitItem[]>([])
const versions = ref<readonly RateVersion[]>([])

/** 概览只读已取的三个列表，不额外发请求。 */
const stats = computed<readonly PayStatItem[]>(() => {
  const pending = versions.value.filter(
    (row) => row.status === 'APPROVING' || row.status === 'PENDING_EFFECT'
  ).length
  const draft = versions.value.filter((row) => row.status === 'DRAFT').length
  const effective = versions.value.filter((row) => row.status === 'EFFECTIVE').length
  const lowest = merchantRates.value.reduce<number | null>(
    (min, row) => (min === null || row.rate_bp < min ? row.rate_bp : min),
    null
  )
  return [
    {
      label: '生效中版本',
      value: String(effective),
      unit: '个',
      hint: '订单按下单时刻快照计费，调价不重算历史订单'
    },
    {
      label: '在途调价',
      value: String(pending),
      unit: '个',
      tone: pending > 0 ? 'warn' : 'neutral',
      hint: '审批中 + 待生效；同一对象不允许并存两个待生效版本'
    },
    {
      label: '草稿',
      value: String(draft),
      unit: '个',
      hint: '草稿不产生版本效应，可继续编辑或删除'
    },
    {
      label: '最低商户费率',
      value: lowest === null ? '—' : formatBp(lowest),
      tone: 'neutral',
      hint: '不得低于该商户可用号源的最低通道成本'
    }
  ]
})

const canRead = computed(() => auth.can('rate.version.read') || auth.can('profit.rule.read'))

/** 错误文案统一走 shared，避免与其它页面口径不一致。 */
const errorText = describeRequestError

async function load(): Promise<void> {
  loading.value = true
  errorMessage.value = ''
  try {
    // 四个列表一次并发取齐：四个页签共用同一份"当前状态"，避免切页签时数字跳动。
    const [merchant, sp, agent, version] = await Promise.all([
      auth.can('rate.version.read') ? fetchMerchantRates() : Promise.resolve([]),
      auth.can('profit.rule.read') ? fetchSpProfits() : Promise.resolve([]),
      auth.can('profit.rule.read') ? fetchAgentProfits() : Promise.resolve([]),
      auth.can('rate.version.read') ? fetchRateVersions() : Promise.resolve([])
    ])
    merchantRates.value = merchant
    spProfits.value = sp
    agentProfits.value = agent
    versions.value = version
  } catch (caught) {
    errorMessage.value = errorText(caught)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="rate__header">
      <div>
        <h1 class="page__title">费率与分润配置中心</h1>
        <p class="page__hint">
          恒等式 <strong>商户费率 = 通道成本 + 服务商分润 + 平台留存</strong>
          是硬约束；调价五步（试算 → 校验 → 审批 → 生效 → 快照）顺序不可跳。
        </p>
      </div>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      title="没有访问费率配置的权限"
      description="当前账号缺少「费率版本读取」或「分润规则读取」权限。如需配置商户费率，请联系平台商务为你开通。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="费率概览" />

      <PayPageState
        v-if="loading"
        state="loading"
        title="加载中"
        description="正在读取商户费率、分润规则与版本台账。"
      />

      <PayPageState
        v-else-if="errorMessage"
        state="error"
        title="费率数据加载失败"
        :description="errorMessage"
        @retry="load"
      />

      <template v-else>
        <SegmentedControl
          v-if="tabs.length > 1"
          :items="tabItems"
          :model-value="activeSection"
          label="费率与分润分区"
          @update:model-value="activeSection = $event as TabKey"
        />

        <MerchantRatePanel
          v-if="activeSection === 'merchant' && auth.can('rate.version.read')"
          :rows="merchantRates"
          :versions="versions"
          @refresh="load"
        />
        <SpProfitPanel
          v-else-if="activeSection === 'sp' && auth.can('profit.rule.read')"
          :rows="spProfits"
          :agents="agentProfits"
          @refresh="load"
        />
        <AgentProfitPanel
          v-else-if="activeSection === 'agent' && auth.can('profit.rule.read')"
          :rows="agentProfits"
          :sp-profits="spProfits"
          @refresh="load"
        />
        <RateVersionPanel
          v-else-if="activeSection === 'version' && auth.can('rate.version.read')"
          :rows="versions"
          :empty-text="PAY_EMPTY_SCENARIO_TEXT['E-03'].replace('{对象}', '费率版本')"
          @refresh="load"
        />
      </template>
    </template>
  </section>
</template>

<style scoped>
.rate__header {
  margin-bottom: var(--space-4);
}

.rate__header strong {
  color: var(--ink-2);
  font-weight: 600;
}
</style>
