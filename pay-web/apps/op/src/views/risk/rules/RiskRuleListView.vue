<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { useListFilter } from '@/composables/useListFilter'
import { createIdempotencyKey, displayValue, statusLabel } from '@pos-web/shared'
import {DictText,
  CrudPage,
  FormDrawer,
  PayDataTable,
  PayDetailPanel,
  PayQueryForm,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn
  } from '@pos-web/ui'
import {
  fetchRiskRuleDetail,
  fetchRiskRules,
  publishRiskRule,
  type RiskRule,
  type RiskRuleDraft
} from '@/api/risk'
import { session } from '@/stores/instance'
import RiskRuleForm from '../RiskRuleForm.vue'

/** P-OP-08 风控规则（独立页面）。
 *
 * 从 `RiskRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 名单库 / 巡检评级 / 处置报送 / 司法保全各自独立成页，本页只做规则本身。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('risk.rule.read')
const canUpdate = auth.can('risk.rule.update') && !readonly

const { rows, status: listStatus, errorMessage, load } = useList<RiskRule>(fetchRiskRules)
const detail = ref<RiskRule | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showForm = ref(false)
const editing = ref<RiskRule | null>(null)
const saving = ref(false)

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

/**
 * 列必须与接口实际返回的字段一致（`FixtureRiskRule`）。
 * 见 `api/risk.ts` 的 `RiskRule` 注释：这里曾有一整套不存在的字段名，
 * 导致列表的版本/对象/维度/优先级四列全空。
 */
const columns: readonly PayTableColumn[] = [
  { key: 'rule_no', title: '规则号', dataIndex: 'rule_no', width: 130 },
  { key: 'rule_name', title: '规则名称', dataIndex: 'rule_name', width: 170 },
  { key: 'risk_level', title: '风险等级', dataIndex: 'risk_level', width: 100 },
  { key: 'scene', title: '适用场景', dataIndex: 'scene', width: 100 },
  { key: 'threshold', title: '触发阈值', dataIndex: 'threshold', width: 180 },
  { key: 'action', title: '处置动作', dataIndex: 'action', width: 110 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'hit_count', title: '命中次数', dataIndex: 'hit_count', width: 100, align: 'right' },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 140 }
]

/**
 * 详情项，一一对应接口真实字段。
 *
 * ⚠️ **每个 value 都必须过 `displayValue`（或字典）**，绝不裸写 `String(value.xxx)`：
 * `String(undefined)` 会渲染出字面量 "undefined" —— 那正是用户截图里看到的问题。
 * `displayValue` 把 undefined / null / 空串统一成 "—"。
 */
const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '规则编号', value: displayValue(value.rule_no) },
    { label: '规则名称', value: displayValue(value.rule_name) },
    // 风险等级是枚举码（LOW/MEDIUM/HIGH）→ 必须走字典，不能显英文
    { label: '风险等级', value: statusLabel('riskLevel', value.risk_level) },
    { label: '适用场景', value: displayValue(value.scene) },
    { label: '触发阈值', value: displayValue(value.threshold) },
    { label: '处置动作', value: displayValue(value.action) },
    { label: '状态', value: statusLabel('riskRule', value.status) },
    { label: '版本号', value: displayValue(value.version_no) },
    { label: '命中次数', value: displayValue(value.hit_count) }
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

/** 弹窗底栏的提交按钮：转交给表单内部的校验与提交（表单自己收集字段）。 */
function submitForm(): void {
  const form = document.querySelector<HTMLFormElement>('.pay-modal__body form')
  form?.requestSubmit()
}

/**
 * 列表筛选。
 *
 * 风险规则接口不接受筛选参数，全量返回后在页面内筛。
 * 关键字同时匹配规则号与名称 —— 运营记得住名称，排障时拿的是规则号。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter<RiskRule>(
  rows,
  {
    searchable: (row) => [row.rule_no, row.rule_name, row.scene],
    statusOf: (row) => row.status,
    statusOptions: ['ENABLED', 'DISABLED']
  }
)

onMounted(() => {
  void load()
})
</script>

<template>
  <CrudPage
    title="风控规则"
    description="规则决定拦不拦。按优先级匹配订单金额、频次、地域等维度，命中即执行对应动作。"
  >
    <template #actions>
      <button v-if="canUpdate" type="button" class="button" @click="openCreate">新建规则</button>
    </template>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="风控规则详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="规则号 / 名称 / 场景"
          aria-label="按规则号、名称或场景搜索"
        />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status" aria-label="按状态筛选">
          <option value="">全部状态</option>
          <option value="ENABLED">{{ statusLabel('riskRule', 'ENABLED') }}</option>
          <option value="DISABLED">{{ statusLabel('riskRule', 'DISABLED') }}</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="page__info">
      当前没有匹配的规则。可以清空关键字或放宽状态条件，再点「查询」。
    </p>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="visibleRows"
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
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <DictText
          v-else-if="column.key === 'risk_level'"
          kind="riskLevel"
          :code="record['risk_level'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>

      <template #actions="{ record }">
        <div class="risk-rules__actions">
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
        </div>
      </template>
    </PayDataTable>

    <!-- 表单用弹窗：新建与编辑共用，不再占页面纵向空间 -->
    <FormDrawer
      :open="showForm"
      :title="editing ? `编辑规则 ${editing.rule_no}` : '新建规则'"
      subtitle="规则发布即生效，按优先级从高到低匹配；停用后历史命中记录仍保留可查。"
      width="lg"
      :submitting="saving"
      submit-text="发布规则"
      @close="showForm = false"
      @submit="submitForm"
    >
      <RiskRuleForm
        :key="editing?.rule_no ?? 'new'"
        :initial="editing"
        :saving="saving"
        @submit="publish"
        @cancel="showForm = false"
      />
    </FormDrawer>

    <template #band>
      <div class="risk-rules-band__item">
        <span class="risk-rules-band__label">规则的生效方式</span>
        <p class="risk-rules-band__hint">
          发布即生效，按优先级从高到低匹配；停用后历史命中记录仍保留可查。
        </p>
      </div>
      <div class="risk-rules-band__item">
        <span class="risk-rules-band__label">名单与规则的分工</span>
        <p class="risk-rules-band__hint">
          名单是"这个主体不做"，规则是"这个动作要拦"；两者独立授权、独立留痕。
        </p>
      </div>
      <div class="risk-rules-band__item">
        <span class="risk-rules-band__label">优先级冲突</span>
        <p class="risk-rules-band__hint">
          多条规则同时命中时，优先级高的先执行；优先级相同则按创建时间先后。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.risk-rules__actions {
  display: flex;
  gap: 12px;
  align-items: center;
}

.risk-rules-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.risk-rules-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.risk-rules-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
