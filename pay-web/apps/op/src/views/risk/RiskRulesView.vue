<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import {
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  PayTabs,
  type PayDetailItem,
  type PayTableColumn,
  type PayTabItem
} from '@pos-web/ui'
import {
  fetchRiskRuleDetail,
  fetchRiskRules,
  publishRiskRule,
  type RiskRule,
  type RiskRuleDraft
} from '@/api/risk'
import { session } from '@/stores/instance'
import RiskDispositionPanel from './RiskDispositionPanel.vue'
import RiskHoldPanel from './RiskHoldPanel.vue'
import RiskInspectionPanel from './RiskInspectionPanel.vue'
import RiskListsPanel from './RiskListsPanel.vue'
import RiskRuleForm from './RiskRuleForm.vue'

/** P-OP-08 风控与合规：规则 / 名单 / 巡检评级 / 处置四块（08 §3 ⑧）。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('risk.rule.read')
const canUpdate = auth.can('risk.rule.update') && !readonly

type TabKey = 'rule' | 'list' | 'inspect' | 'dispose' | 'hold'

const TAB_DEFS: readonly { key: TabKey; label: string; code: string }[] = [
  { key: 'rule', label: '规则', code: 'risk.rule.read' },
  { key: 'list', label: '名单库', code: 'risk.list.read' },
  { key: 'inspect', label: '巡检与评级', code: 'risk.inspection.read' },
  { key: 'dispose', label: '处置与报送', code: 'risk.disposition.read' },
  /*
   * 司法保全独立成页签，不塞进「处置与报送」。
   * 理由：保全是**外部强制**（法院/监管来函）驱动的合规动作，
   * 与平台主动的风险处置不是同一条业务流程；混在一起会让
   * "谁有权发起"与"谁有权解除"两个权限点无法分开授权。
   */
  { key: 'hold', label: '司法保全', code: 'risk.hold.read' }
]

const tabs = computed(() => TAB_DEFS.filter((tab) => auth.can(tab.code)))
const tabItems = computed<readonly PayTabItem[]>(() =>
  tabs.value.map((tab) => ({ key: tab.key, label: tab.label }))
)
const activeTab = ref<TabKey>('rule')

const { rows, status: listStatus, errorMessage, load } = useList<RiskRule>(fetchRiskRules)
const detail = ref<RiskRule | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showForm = ref(false)
const editing = ref<RiskRule | null>(null)
const saving = ref(false)

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'rule_no', title: '规则号', dataIndex: 'rule_no', width: 150 },
  { key: 'rule_version', title: '版本', dataIndex: 'rule_version', width: 80 },
  { key: 'rule_type', title: '对象', dataIndex: 'rule_type', width: 110 },
  { key: 'dimension', title: '维度', dataIndex: 'dimension', width: 100 },
  { key: 'action', title: '动作', dataIndex: 'action', width: 90 },
  { key: 'priority', title: '优先级', dataIndex: 'priority', width: 80, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 140 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '规则号', value: value.rule_no },
    { label: '版本', value: value.rule_version },
    { label: '规则对象', value: value.rule_type },
    { label: '维度', value: value.dimension },
    { label: '动作', value: value.action },
    { label: '优先级', value: String(value.priority) },
    { label: '状态', value: value.status },
    { label: '生效时间', value: formatDateTime(value.effective_from) },
    { label: '条件 JSON', value: value.condition_json }
  ]
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchRiskRuleDetail(String(row['rule_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  editing.value = rows.value.find((item) => item.rule_no === row['rule_no']) ?? null
  showForm.value = true
}

async function publish(draft: RiskRuleDraft): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await publishRiskRule(draft, createIdempotencyKey())
    showForm.value = false
    editing.value = null
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">风控与合规</h1>
        <p class="page__hint">
          规则、名单、巡检、处置四块同页：规则决定拦不拦，名单决定拦谁，巡检与处置留下可解释的痕迹。
        </p>
      </div>
      <button
        v-if="canUpdate && activeTab === 'rule'"
        type="button"
        class="primary-button"
        @click="openCreate"
      >
        新建规则
      </button>
    </header>

    <PayTabs v-if="tabs.length > 1" v-model="activeTab" :items="tabItems" label="风控模块" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <template v-if="activeTab === 'rule'">
      <RiskRuleForm
        v-if="showForm"
        :key="editing?.rule_no ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="publish"
        @cancel="showForm = false"
      />

      <PayDetailPanel
        v-if="detail"
        title="风控规则详情"
        :items="detailItems"
        :loading="detailLoading"
        @close="detail = null"
      />

      <PayDataTable
        :columns="columns"
        :rows="rows"
        row-key="rule_no"
        :state="tableState"
        :loading="listStatus === 'loading'"
        :error-text="errorMessage"
        empty-text="暂无风控规则"
        empty-art
        @retry="load"
      >
        <template #bodyCell="{ column, record }">
          <PayStatusTag
            v-if="column.key === 'status'"
            kind="riskRule"
            :code="String(record.status ?? '')"
          />
          <span v-else>{{ record[column.key] ?? '—' }}</span>
        </template>

        <template #actions="{ record }">
          <button
            v-if="auth.can('risk.rule.detail')"
            type="button"
            class="link-button"
            @click="openDetail(record)"
          >
            详情
          </button>
          <button v-if="canUpdate" type="button" class="link-button" @click="openEdit(record)">
            编辑
          </button>
        </template>
      </PayDataTable>
    </template>

    <RiskListsPanel v-else-if="activeTab === 'list'" />
    <RiskInspectionPanel v-else-if="activeTab === 'inspect'" />
    <div v-else-if="activeTab === 'dispose'" class="dispose">
      <RiskDispositionPanel />
    </div>
    <RiskHoldPanel v-else-if="activeTab === 'hold'" />
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.pay-tabs {
  margin-bottom: 16px;
}

.dispose {
  display: flex;
  flex-direction: column;
  gap: 28px;
}

.primary-button {
  padding: 6px 16px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: 12px;
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}
</style>
