<script setup lang="ts">
import { computed, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayDataTable, PayStatStrip, type PayStatItem, type PayTableColumn } from '@pos-web/ui'
import { saveAgentProfits, type AgentProfitItem, type SpProfitView } from '@/api/rate'
import { checkAgentChain, formatBp, type AgentProfitRule } from '@/api/rate-rules'
import { session } from '@/stores/instance'
import { PAY_EMPTY_SCENARIO_TEXT } from '@pos-web/ui'
import { cell } from '../../table-cell'
import PromoterList from './PromoterList.vue'

/**
 * 代理分润页签（需求 §5.7.4）。
 *
 * 四条规则全部可机检，界面实时提示并**直接禁用保存**，不做"保存后报错"：
 * ① 第 4 级提交即拒绝（不提供"只读展示"后门）；
 * ② 下级 ≤ 上级（相等允许，倒挂拒绝）；
 * ③ 各级合计 ≤ 服务商应得（超出即拒绝，不保存后扣减）；
 * ④ 推广员不进比率链，单独配计酬规则。
 */
const props = defineProps<{
  rows: readonly AgentProfitItem[]
  spProfits: readonly SpProfitView[]
}>()

const emit = defineEmits<{ refresh: [] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canWrite = auth.can('profit.rule.write') && !readonly

const activeSpNo = ref(props.spProfits[0]?.sp_no ?? '')
const drafts = ref<Record<string, number>>({})
const busy = ref(false)
const actionError = ref('')
const actionNotice = ref('')

/** 当前服务商的分润应得（第 2 级的上级）。 */
const spProfitBp = computed(
  () => props.spProfits.find((row) => row.sp_no === activeSpNo.value)?.profit_bp ?? 0
)

const agentsOfSp = computed(() => props.rows.filter((row) => row.sp_no === activeSpNo.value))
const chainAgents = computed(() => agentsOfSp.value.filter((row) => row.kind === 'AGENT'))
const promoters = computed(() => agentsOfSp.value.filter((row) => row.kind === 'PROMOTER'))

/** 把草稿套进规则集，用与接口同一套函数做校验。 */
const rules = computed<readonly AgentProfitRule[]>(() =>
  chainAgents.value.map((row) => ({
    agent_no: row.agent_no,
    agent_name: row.agent_name,
    level: (row.level === 0 ? 2 : row.level) as AgentProfitRule['level'],
    profit_bp: drafts.value[row.agent_no] ?? row.profit_bp,
    parent_agent_no: row.parent_agent_no
  }))
)

const chainResult = computed(() => checkAgentChain(rules.value, spProfitBp.value))

const stats = computed<readonly PayStatItem[]>(() => {
  const result = chainResult.value
  return [
    {
      label: '服务商应得',
      value: formatBp(spProfitBp.value),
      hint: '来自服务商分润规则，代理只能在此额度内分配'
    },
    {
      label: '已分配',
      value: formatBp(result.allocated_bp),
      tone: result.allocated_bp > spProfitBp.value ? 'down' : 'neutral'
    },
    {
      label: '剩余可分配',
      value: formatBp(result.remain_bp),
      tone: result.remain_bp === 0 ? 'warn' : 'up',
      hint: result.remain_bp === 0 ? '已用满，再增加会被拒绝保存' : '剩余归服务商自己'
    },
    {
      label: '最大可设（单笔）',
      value: formatBp(result.max_allowed_bp),
      hint: '超限时这个数会直接告诉用户"最多只能设到多少"'
    }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'agent_name', title: '代理名称', dataIndex: 'agent_name', width: 200 },
  { key: 'agent_no', title: '代理编号', dataIndex: 'agent_no', width: 180 },
  { key: 'level', title: '层级', dataIndex: 'level', width: 90, align: 'right' },
  { key: 'profit', title: '分润比例', dataIndex: 'profit_display', width: 130, align: 'right' },
  { key: 'parent', title: '上级', dataIndex: 'parent_display', width: 160 },
  { key: 'actions', title: '调整', dataIndex: 'actions', width: 120 }
]

const tableRows = computed(() =>
  chainAgents.value.map((row) => ({
    ...row,
    profit_display: formatBp(drafts.value[row.agent_no] ?? row.profit_bp),
    parent_display:
      row.parent_agent_no === null
        ? '服务商（应得 ' + formatBp(spProfitBp.value) + '）'
        : (props.rows.find((item) => item.agent_no === row.parent_agent_no)?.agent_name ?? '—')
  }))
)

function onDraft(agentNo: string, value: string): void {
  const parsed = Number(value)
  if (!Number.isInteger(parsed) || parsed < 0) return
  drafts.value = { ...drafts.value, [agentNo]: parsed }
}

function resetDrafts(): void {
  drafts.value = {}
  actionError.value = ''
  actionNotice.value = ''
}

async function save(): Promise<void> {
  if (!chainResult.value.ok) {
    actionError.value = chainResult.value.violations.map((item) => item.message).join('；')
    return
  }
  actionError.value = ''
  actionNotice.value = ''
  busy.value = true
  try {
    const result = await saveAgentProfits(
      {
        sp_no: activeSpNo.value,
        rules: chainAgents.value.map((row) => ({
          agent_no: row.agent_no,
          profit_bp: drafts.value[row.agent_no] ?? row.profit_bp
        }))
      },
      createIdempotencyKey()
    )
    actionNotice.value =
      `已保存。已分配 ${formatBp(result.allocated_bp)}，剩余可分配 ${formatBp(result.remain_bp)}。` +
      '保存会生成新版本，历史订单按原快照计费。'
    drafts.value = {}
    emit('refresh')
  } catch (caught) {
    actionError.value =
      caught instanceof Error
        ? `${caught.message}${
            'requestId' in caught && typeof caught.requestId === 'string'
              ? `（request_id：${caught.requestId}）`
              : ''
          }`
        : '保存失败，请稍后重试'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="pane">
    <PayStatStrip :items="stats" label="代理分润额度" />

    <div class="toolbar">
      <label class="field">
        <span>服务商</span>
        <select v-model="activeSpNo">
          <option v-for="sp in spProfits" :key="sp.sp_no" :value="sp.sp_no">
            {{ sp.sp_name }}（{{ sp.profit_display }}）
          </option>
        </select>
      </label>
      <button v-if="canWrite" type="button" class="button is-ghost" :disabled="busy" @click="resetDrafts">
        还原改动
      </button>
      <button
        v-if="canWrite"
        type="button"
        class="button"
        :disabled="busy || !chainResult.ok"
        @click="save"
      >
        {{ busy ? '保存中' : '保存分润规则' }}
      </button>
    </div>

    <ul v-if="chainResult.violations.length > 0" class="violations" role="alert">
      <li v-for="(item, index) in chainResult.violations" :key="index">{{ item.message }}</li>
    </ul>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionNotice" class="page__info" role="status">{{ actionNotice }}</p>

    <PayDataTable
      :columns="columns"
      :rows="tableRows"
      row-key="agent_no"
      :empty-text="
        PAY_EMPTY_SCENARIO_TEXT['E-03'].replace('{对象}', '下级代理') +
        '。服务商可邀请下级代理或推广员，通过后再在此分配比例。'
      "
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'profit'" class="amount">{{ record.profit_display }}</span>
        <span v-else>{{ cell(record, column) ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <input
          v-if="canWrite"
          class="bp-input"
          inputmode="numeric"
          :value="record.profit_bp"
          @input="onDraft(String(record.agent_no), ($event.target as HTMLInputElement).value)"
        />
        <span v-else class="amount">{{ record.profit_display }}</span>
      </template>
    </PayDataTable>

    <PromoterList :promoters="promoters" />

  </div>
</template>

<style scoped>
.pane {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  margin-top: var(--space-4);
}

.toolbar {
  display: flex;
  gap: var(--space-3);
  align-items: flex-end;
  padding: var(--space-3) var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.violations {
  padding: var(--space-2) var(--space-3) var(--space-2) var(--space-8);
  margin: 0;
  color: var(--down);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.amount {
  font-variant-numeric: tabular-nums;
  font-weight: 500;
}

.bp-input {
  width: 72px;
  height: 26px;
  padding: 0 var(--space-2);
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.button {
  height: 32px;
  padding: 0 var(--space-4);
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

.button.is-ghost {
  color: var(--ink-2);
  background: var(--bg);
  border-color: var(--border-strong);
}

/* toolbar 规则特异性（0,2,0）高于裸 .button，置后满足 no-descending-specificity。 */
.toolbar .button {
  margin-left: auto;
}

.toolbar .button + .button {
  margin-left: 0;
}
</style>
