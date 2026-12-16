<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { PayPageState, PayTabs, type PayTabItem } from '@pos-web/ui'
import { fetchPartnerProfile, type PartnerSpView } from '@/api/partner'
import { session } from '@/stores/instance'
import UnopenedCard from './biz/UnopenedCard.vue'
import PartnerProfilePanel from './biz/PartnerProfilePanel.vue'
import PartnerDepositPanel from './biz/PartnerDepositPanel.vue'

/**
 * P-SP-10 商务与财务（sp.profile.self.read）——08 §2.2 要求五块一处看全：
 * ① 合同 ② 保证金 ③ 下级代理 ④ 分润 ⑤ 结算账户与差异。
 *
 * 现状：②只有应缴字段，③④已有独立页面，①⑤后端无契约。
 * 无接口的两块按“未开通”如实说明，不摆假数据；③④给真实入口而不是复制一份列表。
 */
const auth = session().auth
const canRead = auth.can('sp.profile.self.read')

type TabKey = 'profile' | 'contract' | 'deposit' | 'account' | 'links'

const TABS: readonly { key: TabKey; label: string; code: string }[] = [
  { key: 'profile', label: '资料', code: 'sp.profile.self.read' },
  { key: 'deposit', label: '保证金', code: 'sp.profile.self.read' },
  { key: 'contract', label: '合同', code: 'sp.profile.self.read' },
  { key: 'account', label: '结算账户与差异', code: 'sp.profile.self.read' },
  { key: 'links', label: '代理与分润', code: 'sp.profile.self.read' }
]

const tabs = computed(() => TABS.filter((tab) => auth.can(tab.code)))
const tabItems = computed<readonly PayTabItem[]>(() =>
  tabs.value.map((tab) => ({ key: tab.key, label: tab.label }))
)
/**
 * 详情分区（不是页面级页签）：资料 / 保证金 / 合同是**同一个服务商主体**的三个切面，共享同一份主体数据；拆成三页会各请求一次并可能看到不一致。
 * 命名为 `activeSection` 以在语义上与"页面级页签"区分开。
 */
const activeSection = ref<TabKey>('profile')

const profile = ref<PartnerSpView | null>(null)
const loading = ref(false)
const error = ref('')

const state = computed(() => {
  if (!canRead) return 'forbidden'
  if (loading.value) return 'loading'
  if (error.value) return 'error'
  return profile.value ? 'ready' : 'empty'
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    profile.value = await fetchPartnerProfile()
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">商务与财务</h1>
        <p class="page__hint">
          合同、保证金、代理、分润、结算账户五块按页签收拢；只显示本服务商数据，不出现其他服务商与成本。
        </p>
      </div>
    </header>

    <PayPageState v-if="state !== 'ready'" :state="state" :description="error" @retry="load" />

    <template v-else-if="profile">
      <PayTabs
        v-if="tabs.length > 1"
        v-model="activeSection"
        :items="tabItems"
        label="商务与财务视图"
      />

      <PartnerProfilePanel
        v-if="activeSection === 'profile'"
        :profile="profile"
        @saved="(value) => (profile = value)"
      />

      <PartnerDepositPanel v-else-if="activeSection === 'deposit'" :profile="profile" />

      <UnopenedCard
        v-else-if="activeSection === 'contract'"
        title="合同：模板、签署与到期预警"
        missing="合同模板库、电子签署、版本与生效期、30/15/7 天到期预警四类接口"
        impact="服务商无法自查合同版本与到期日，续签只能等平台通知"
        next="平台补 /v1/partner/contract 系列契约后接入；当前合同原件与到期日走服务商经理线下确认"
      />

      <UnopenedCard
        v-else-if="activeSection === 'account'"
        title="结算账户与对账差异"
        missing="结算账户（脱敏）查询、账户变更、按号源维度的对账差异接口"
        impact="到账账户变更要走线下；差异只能看到结算单汇总，定位不到具体号源"
        next="先看「结算单」页确认应收应付；差异明细由平台按号源导出后提供"
      />

      <nav v-else class="links">
        <RouterLink class="link-card" to="/partner/agents">
          <strong>下级代理与推广员</strong>
          <span>二级/三级代理、邀请码、归属与业绩</span>
        </RouterLink>
        <RouterLink class="link-card" to="/partner/profit">
          <strong>分润账单</strong>
          <span>日/周/月账单、发放记录、明细下钻</span>
        </RouterLink>
        <RouterLink class="link-card" to="/partner/settlements">
          <strong>结算单</strong>
          <span>结算批次、应结与已结、明细下钻</span>
        </RouterLink>
        <RouterLink class="link-card" to="/partner/route-view">
          <strong>路由可见范围</strong>
          <span>只看自己号源的排序结果，不含规则与成本</span>
        </RouterLink>
      </nav>
    </template>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 8px;
}

.links {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
}

.link-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 16px 18px;
  text-decoration: none;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  transition: border-color 180ms var(--ease-spring, ease);
}

.link-card:hover {
  border-color: var(--pay-color-primary);
}

.link-card strong {
  color: var(--ink-1);
  font-size: var(--text-body);
}

.link-card span {
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
