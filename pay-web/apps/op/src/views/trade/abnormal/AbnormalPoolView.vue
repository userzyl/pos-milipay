<script setup lang="ts">
import { computed, onMounted, reactive } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import {
  CrudPage,
  PayDataTable,
  PayPageState,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  closeAbnormalOrder,
  fetchAbnormalOrders,
  type AbnormalOrderView
} from '@/api/trade'
import { session } from '@/stores/instance'

/**
 * P-OP-06 异常池（独立页面）。
 *
 * 从 `TradeOrdersView.vue` 底部的「异常单池」区块拆出（用户裁决：功能只从侧栏进）。
 * 为什么值得独立成页：
 *   - 异常单是**待办队列**，需要自己的筛选、分页与统计；
 *   - 它原本挂在交易流水页最下方，用户必须先滚过整张流水表才能看到，
 *     而"有异常要处置"恰恰是需要第一时间看到的；
 *   - 权限码 `trade.abnormal.read` 独立于 `trade.order.page`，
 *     只做异常处置的岗位此前必须先有交易流水权限。
 *
 * 处置规则不变（04 §6.3）：**仅 RESOLVED 状态可显式关闭**，
 * HANDLING 需先转 RESOLVED；关闭需 `trade.abnormal.write` 且非只读。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('trade.abnormal.read')
const canClose = auth.can('trade.abnormal.write') && !readonly

const filters = reactive({ pool_type: '', status: '' })
const actionError = reactive({ message: '' })

const {
  rows,
  status,
  errorMessage,
  total,
  page,
  pageSize,
  load,
  search,
  reset,
  setPage
} = usePagedList<AbnormalOrderView>(fetchAbnormalOrders)

const tableState = computed(() => (canRead ? status.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 190, priority: 1 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120, priority: 2 },
  { key: 'pool_type', title: '池类型', dataIndex: 'pool_type', width: 100, priority: 2 },
  {
    key: 'query_count',
    title: '查询次数',
    dataIndex: 'query_count',
    width: 90,
    align: 'right',
    priority: 3
  },
  { key: 'deadline_at', title: '截止时间', dataIndex: 'deadline_at', width: 180, priority: 2 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110, priority: 2 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 130, priority: 1 }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const open = all.filter((row) => String(row['status'] ?? '') === 'OPEN').length
  const resolved = all.filter((row) => String(row['status'] ?? '') === 'RESOLVED').length
  return [
    {
      label: '本页异常单',
      value: String(all.length),
      unit: '条',
      hint: '当前筛选条件下这一页的异常单数量'
    },
    {
      label: '待处理',
      value: String(open),
      unit: '条',
      tone: open > 0 ? 'warn' : 'neutral',
      hint: '24 小时到期会自动落为已出结论或已忽略'
    },
    {
      label: '已出结论待关闭',
      value: String(resolved),
      unit: '条',
      tone: 'neutral',
      hint: '已出结论但尚未关闭，关闭后不再出现在此列表'
    }
  ]
})

function cellValue(record: Record<string, unknown>, key: string): string {
  const value = record[key]
  return value === null || value === undefined || value === '' ? '—' : String(value)
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

function onSearch(): void {
  void search({
    pool_type: filters.pool_type || undefined,
    status: filters.status || undefined
  })
}

function onReset(): void {
  filters.pool_type = ''
  filters.status = ''
  void reset()
}

async function closeRow(row: Record<string, unknown>): Promise<void> {
  const payNo = String(row['pay_no'] ?? '')
  const tenantId = String(row['tenant_id'] ?? '')
  const poolType = String(row['pool_type'] ?? '')
  if (String(row['status'] ?? '') !== 'RESOLVED') {
    actionError.message = '仅 RESOLVED 状态的异常单可关闭，HANDLING 需先转 RESOLVED'
    return
  }
  const resolutionInput = window.prompt(`异常单 ${payNo} 的处理结论（必填）`)
  if (resolutionInput === null) return
  const resolution = resolutionInput.trim()
  if (!resolution) {
    actionError.message = '处理结论不能为空'
    return
  }
  const reasonInput = window.prompt(`异常单 ${payNo} 的原因码（可选）`)
  if (reasonInput === null) return
  actionError.message = ''
  try {
    await closeAbnormalOrder(
      {
        tenant_id: tenantId,
        pay_no: payNo,
        pool_type: poolType,
        resolution,
        ...(reasonInput.trim() ? { reason_code: reasonInput.trim() } : {})
      },
      createIdempotencyKey()
    )
    await load()
  } catch (caught) {
    actionError.message = errorOf(caught)
  }
}

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <CrudPage
    title="异常池"
    description="没查出结果的交易都落在这里。24 小时内必须给出结论，否则自动落为已出结论或已忽略。"
  >
    <template #overview>
      <PayStatStrip :items="stats" label="异常池概览" />
    </template>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「异常池」的读取权限。该权限独立于交易流水，请向管理员单独申请。"
    />

    <template v-else>
      <p v-if="actionError.message" class="page__error" role="alert">{{ actionError.message }}</p>

      <PayQueryForm :loading="status === 'loading'" @search="onSearch" @reset="onReset">
        <label class="field">
          <span>池类型</span>
          <input v-model="filters.pool_type" placeholder="如 UNKNOWN / TIMEOUT" />
        </label>
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status">
            <option value="">全部</option>
            <option value="OPEN">待处理</option>
            <option value="RESOLVED">已出结论</option>
            <option value="CLOSED">已关闭</option>
          </select>
        </label>
      </PayQueryForm>

      <PayDataTable
      :searchable="false"
        :columns="columns"
        :rows="rows"
        row-key="id"
        :state="tableState"
        :loading="status === 'loading'"
        :error-text="errorMessage"
        empty-text="当前条件下没有异常单。这里只收「没查出结果」的交易——查不到不代表没发生，可换池类型或放宽条件重试。"
        empty-art
        :total="total"
        :page="page"
        :page-size="pageSize"
        @retry="load"
        @page-change="setPage"
      >
        <template #bodyCell="{ column, record }">
          <PayStatusTag
            v-if="column.key === 'pool_type'"
            dict="abnormalPoolType"
            :code="String(record.pool_type ?? '')"
          />
          <span v-else-if="column.key === 'deadline_at'">
            {{ formatDateTime(String(record.deadline_at ?? '')) }}
          </span>
          <PayStatusTag
            v-else-if="column.key === 'status'"
            kind="abnormal"
            :code="String(record.status ?? '')"
          />
          <span v-else>{{ cellValue(record, column.key) }}</span>
        </template>

        <template #actions="{ record }">
          <button
            v-if="canClose && record.status === 'RESOLVED'"
            type="button"
            class="link-button is-danger"
            @click="closeRow(record)"
          >
            关闭异常单
          </button>
          <span v-else-if="record.status === 'HANDLING'" class="abnormal__note">
            先转已出结论
          </span>
        </template>
      </PayDataTable>
    </template>

    <template #band>
      <div class="abnormal-band__item">
        <span class="abnormal-band__label">什么交易会进来</span>
        <p class="abnormal-band__hint">
          支付结果未知、超时未回调、查单多次仍不确定、渠道返回未收录的码——都会落进异常池。
        </p>
      </div>
      <div class="abnormal-band__item">
        <span class="abnormal-band__label">24 小时自动落定</span>
        <p class="abnormal-band__hint">
          到期未人工处理会自动落成「已出结论」或「已忽略」，不会无限占用队列。
        </p>
      </div>
      <div class="abnormal-band__item">
        <span class="abnormal-band__label">关闭要写结论</span>
        <p class="abnormal-band__hint">
          只有「已出结论」可关闭，且必须填处理结论；这是资金争议时唯一的依据。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.abnormal__note {
  color: var(--ink-4);
  font-size: var(--text-micro);
  white-space: nowrap;
}

.abnormal-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.abnormal-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.abnormal-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
