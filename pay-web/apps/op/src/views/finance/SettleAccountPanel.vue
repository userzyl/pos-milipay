<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList } from '@pos-web/access'
import { formatDateTime, formatMoney, displayValue } from '@pos-web/shared'
import {DictText,
  PayAmount,
  PayDataTable,
  PayStatStrip,
  type PayStatItem,
  type PayTableColumn } from '@pos-web/ui'
import {
  fetchAccountFlows,
  fetchBalances,
  type AccountBalance,
  type AccountFlow
} from '@/api/settle'
import { session } from '@/stores/instance'

/** 账户余额与流水（10.1 余额与账户、10.5 内部记账与尾差）。 */
const auth = session().auth
const canBalanceRead = auth.can('finance.settlement.balanceread')
const canFlowRead = auth.can('finance.settlement.flowread')

const filters = reactive({ tenant_id: '' })
const balances = useList<AccountBalance>(() =>
  fetchBalances({ tenant_id: filters.tenant_id || undefined })
)
const flows = useList<AccountFlow>(() =>
  fetchAccountFlows({ tenant_id: filters.tenant_id || undefined })
)
const tab = ref<'balance' | 'flow'>('balance')

const balanceColumns: readonly PayTableColumn[] = [
  { key: 'account_no', title: '账户号', dataIndex: 'account_no', width: 170 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'account_type', title: '类型', dataIndex: 'account_type', width: 110 },
  { key: 'balance', title: '余额', dataIndex: 'balance', width: 130, align: 'right' },
  { key: 'available', title: '可用', dataIndex: 'available', width: 130, align: 'right' },
  { key: 'frozen', title: '冻结', dataIndex: 'frozen', width: 120, align: 'right' },
  { key: 'in_transit', title: '在途', dataIndex: 'in_transit', width: 120, align: 'right' },
  { key: 'last_check_at', title: '上次核对', dataIndex: 'last_check_at', width: 160 }
]

const flowColumns: readonly PayTableColumn[] = [
  { key: 'flow_no', title: '流水号', dataIndex: 'flow_no', width: 160 },
  { key: 'biz_type', title: '业务', dataIndex: 'biz_type', width: 110 },
  { key: 'direction', title: '方向', dataIndex: 'direction', width: 80 },
  { key: 'amount', title: '金额', dataIndex: 'amount', width: 120, align: 'right' },
  {
    key: 'available_after',
    title: '可用后',
    dataIndex: 'available_after',
    width: 120,
    align: 'right'
  },
  { key: 'frozen_after', title: '冻结后', dataIndex: 'frozen_after', width: 120, align: 'right' },
  { key: 'ref_no', title: '关联单号', dataIndex: 'ref_no', width: 160 },
  { key: 'occurred_at', title: '发生时间', dataIndex: 'occurred_at', width: 160 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const rows = balances.rows.value
  const total = rows.reduce((sum, row) => sum + (row.balance ?? 0), 0)
  const available = rows.reduce((sum, row) => sum + (row.available ?? 0), 0)
  const frozen = rows.reduce((sum, row) => sum + (row.frozen ?? 0), 0)
  return [
    { label: '账户余额合计', value: formatMoney({ amountFen: total }) },
    { label: '可用合计', value: formatMoney({ amountFen: available }) },
    {
      label: '冻结合计',
      value: formatMoney({ amountFen: frozen }),
      tone: frozen > 0 ? 'warn' : 'neutral',
      hint: '保全与争议冻结都计入这里'
    }
  ]
})

function refresh(): void {
  if (tab.value === 'balance') void balances.load()
  else void flows.load()
}

onMounted(() => {
  if (canBalanceRead) void balances.load()
  if (canFlowRead) void flows.load()
})
</script>

<template>
  <div class="panel">
    <PayStatStrip :items="stats" label="账户概览" />

    <div class="panel__bar">
      <label class="field">
        <span>租户 ID</span>
        <input v-model="filters.tenant_id" placeholder="可选" @keyup.enter="refresh" />
      </label>
      <div class="segmented" role="radiogroup" aria-label="账户视图（余额或流水）">
        <button
          type="button"
          role="radio"
          class="segmented__item"
          :class="{ 'is-active': tab === 'balance' }"
          :aria-checked="tab === 'balance'"
          @click="tab = 'balance'"
        >
          余额
        </button>
        <button
          type="button"
          role="radio"
          class="segmented__item"
          :class="{ 'is-active': tab === 'flow' }"
          :aria-checked="tab === 'flow'"
          @click="tab = 'flow'"
        >
          流水
        </button>
      </div>
      <button type="button" class="button is-ghost" @click="refresh">刷新</button>
    </div>

    <PayDataTable
      v-if="tab === 'balance'"
      :columns="balanceColumns"
      :rows="balances.rows.value"
      row-key="account_no"
      :state="canBalanceRead ? balances.status.value : 'forbidden'"
      :loading="balances.status.value === 'loading'"
      :error-text="balances.errorMessage.value"
      empty-text="没有账户余额记录"
      empty-art
      @retry="balances.load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount
          v-if="['balance', 'available', 'frozen', 'in_transit'].includes(String(column.key))"
          :amount-fen="Number(record[column.key] ?? 0)"
        />
        <span v-else-if="column.key === 'last_check_at'">
          {{ formatDateTime(record.last_check_at as string | null) }}
        </span>
        <DictText
          v-else-if="column.key === 'account_type'"
          kind="accountType"
          :code="record['account_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'biz_type'"
          kind="approvalBiz"
          :code="record['biz_type'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>
    </PayDataTable>

    <PayDataTable
      v-else
      :columns="flowColumns"
      :rows="flows.rows.value"
      row-key="flow_no"
      :state="canFlowRead ? flows.status.value : 'forbidden'"
      :loading="flows.status.value === 'loading'"
      :error-text="flows.errorMessage.value"
      empty-text="没有流水；余额变化必须对应一条流水"
      @retry="flows.load"
    >
      <template #bodyCell="{ column, record }">
        <PayAmount
          v-if="['amount', 'available_after', 'frozen_after'].includes(String(column.key))"
          :amount-fen="Number(record[column.key] ?? 0)"
        />
        <span v-else-if="column.key === 'occurred_at'">
          {{ formatDateTime(record.occurred_at as string | null) }}
        </span>
        <span v-else-if="column.key === 'direction'">
          {{ record.direction === 'IN' ? '入账' : record.direction === 'OUT' ? '出账' : '—' }}
        </span>
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>
    </PayDataTable>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel__bar {
  display: flex;
  gap: 12px;
  align-items: end;
  flex-wrap: wrap;
}

.segmented {
  display: inline-flex;
  gap: 2px;
  padding: 3px;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.segmented__item {
  padding: 5px 12px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: 12px;
  background: none;
  border: 0;
  border-radius: var(--radius-xs);
  cursor: pointer;
}

.segmented__item.is-active {
  color: var(--ink-1);
  font-weight: 600;
  background: var(--bg);
  box-shadow: var(--shadow-1);
}

.button {
  align-self: end;
  height: 32px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 12px;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
</style>
