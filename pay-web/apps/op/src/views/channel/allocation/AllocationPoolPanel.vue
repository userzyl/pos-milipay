<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, formatFen } from '@pos-web/shared'
import { PayDataTable, PayQueryForm, PayStatusTag, type PayTableColumn } from '@pos-web/ui'
import { useListFilter } from '@/composables/useListFilter'
import {
  describeAllocationBlock,
  recycleQuota,
  type AllocationBySource,
  type AllocationRow
} from '@/api/allocation'
import AllocationAssignForm from './AllocationAssignForm.vue'

/**
 * 分配视图 · 机动池与回收（视角三）。
 *
 * 1. **机动池**：总额度 ×（1 − 机动比例）才是可分配上限，机动部分永不可分配；
 * 2. **回收**：载荷严格按后端 `SourceRevokeRequest` =
 *    `{source_no,mch_no,scene,reason}`。硬规则「有在途不得回收」在服务端执行，
 *    失败原因（blocked_reason，含在途笔数与金额）原样展示。
 *
 * 后端分配 VO 没有 in_transit_fen / open_refund_count / alloc_no，
 * 因此这里不显示伪造在途数，只提示服务端会校验。
 */
const props = defineProps<{
  rows: readonly AllocationBySource[]
  detailRows: readonly AllocationRow[]
  readonly: boolean
}>()

const emit = defineEmits<{ refresh: [] }>()

const columns: readonly PayTableColumn[] = [
  { key: 'source_no', title: '号源', dataIndex: 'source_no', width: 110 },
  { key: 'total_display', title: '总池', dataIndex: 'total_display', width: 130, align: 'right' },
  { key: 'allocated_display', title: '已分配', dataIndex: 'allocated_display', width: 130, align: 'right' },
  { key: 'reserve_display', title: '机动池（不可分配）', dataIndex: 'reserve_display', width: 160, align: 'right' },
  { key: 'allocatable_display', title: '分配上限', dataIndex: 'allocatable_display', width: 140, align: 'right' },
  { key: 'remaining_display', title: '剩余可分配', dataIndex: 'remaining_display', width: 140, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 }
]

const detailColumns: readonly PayTableColumn[] = [
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 150 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 90 },
  { key: 'source_no', title: '号源', dataIndex: 'source_no', width: 110 },
  { key: 'scene', title: '场景', dataIndex: 'scene', width: 120 },
  { key: 'allocated_display', title: '分配额度', dataIndex: 'allocated_display', width: 130, align: 'right' },
  { key: 'used_display', title: '已用', dataIndex: 'used_display', width: 130, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'reclaimable', title: '操作', dataIndex: 'reclaimable', width: 150 }
]

const busy = ref(false)
const notice = ref('')
const error = ref('')

const revokeForm = reactive({ source_no: '', mch_no: '', scene: '', reason: '' })

/**
 * 列表筛选（关键字 + 状态）。
 *
 * 机动池是"还能分给谁"的池子，快照里号源很多；没搜索无法定位某个号源。
 * 明细表（detailRows）同样筛 —— 否则筛完主表，明细里还是全量，看的人会混。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter(
  computed(() => props.rows),
  {
    searchable: (row) => [row.source_no, row.source_name, row.channel_name],
    statusOf: (row) => row.status,
    statusOptions: ['ENABLED', 'DISABLED']
  }
)

const sourceRows = computed(() =>
  visibleRows.value.map((row) => ({
    ...row,
    total_display: formatFen(row.total_quota_fen),
    allocated_display: formatFen(row.allocated_fen),
    reserve_display: formatFen(row.reserve_fen),
    allocatable_display: formatFen(row.allocatable_fen),
    remaining_display: formatFen(row.remaining_fen)
  }))
)

const detailRows = computed(() =>
  props.detailRows
    .filter((row) => {
      // 明细跟着主表的筛选走：主表筛了号源，明细也只显示这些号源的分配关系
      const kw = filters.keyword.trim().toLowerCase()
      const st = filters.status
      if (st && String(row.status ?? '') !== st) return false
      if (!kw) return true
      return (
        row.source_no.toLowerCase().includes(kw) ||
        row.mch_no.toLowerCase().includes(kw) ||
        row.tenant_id.toLowerCase().includes(kw)
      )
    })
    .map((row) => ({
    ...row,
    row_key: `${row.source_no}|${row.tenant_id}|${row.mch_no}|${row.scene ?? 'ALL'}`,
    allocated_display: formatFen(row.allocated_fen),
    used_display: formatFen(row.used_fen)
  }))
)

function prefill(row: AllocationRow): void {
  revokeForm.source_no = row.source_no
  revokeForm.mch_no = row.mch_no
  revokeForm.scene = row.scene ?? ''
  error.value = ''
  notice.value = '已带入号源、商户与场景；请填写回收原因后二次确认。'
}

async function onRelease(): Promise<void> {
  if (!revokeForm.source_no || !revokeForm.mch_no || revokeForm.reason.trim() === '') {
    error.value = '回收必须提供 source_no、mch_no、scene（可留空=不限）与 reason（审计必填）'
    return
  }
  const scene = revokeForm.scene.trim() || null
  if (
    !window.confirm(
      `确认回收商户 ${revokeForm.mch_no} 在号源 ${revokeForm.source_no} 的额度？\n` +
        `场景：${scene ?? '不限'}；原因：${revokeForm.reason.trim()}。\n` +
        '服务端会再次校验在途交易；有在途时会被拒绝。'
    )
  ) {
    return
  }
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    const result = await recycleQuota(
      {
        source_no: revokeForm.source_no,
        mch_no: revokeForm.mch_no,
        scene,
        reason: revokeForm.reason.trim()
      },
      createIdempotencyKey()
    )
    // 后端拒绝时 message 即 blocked_reason（含在途笔数与金额）：原样呈现，不改写。
    notice.value =
      `已回收商户 ${result.mch_no} 在 ${result.source_no} 的额度 ` +
      `${formatFen(result.allocated_fen)}，回收原因已记入审计。`
    revokeForm.reason = ''
    emit('refresh')
  } catch (caught) {
    error.value = describeAllocationBlock(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="panel">
    <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="号源编号 / 名称 / 渠道"
          aria-label="按号源编号、名称或渠道搜索"
        />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status" aria-label="按状态筛选">
          <option value="">全部状态</option>
          <option value="ENABLED">启用</option>
          <option value="DISABLED">停用</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="panel__empty">当前没有匹配的号源。可以清空关键字或放宽状态条件。</p>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="sourceRows"
      row-key="source_no"
      :total="sourceRows.length"
      empty-text="没有可分配额度数据。号源额度由渠道下发，若号源刚开通，额度可能还在同步中。"
      @retry="emit('refresh')"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'status'">
          <PayStatusTag :code="String(text)" kind="source" />
        </template>
        <template v-else-if="column.key === 'remaining_display'">
          <span :class="{ 'is-empty': Number(record['remaining_fen']) === 0 }">{{ text }}</span>
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>

    <!-- 额度生命周期：先分配、后回收 -->
    <AllocationAssignForm :rows="rows" :readonly="readonly" @refresh="emit('refresh')" />

    <h3 class="panel__sub">回收额度</h3>
    <p class="panel__hint">
      <strong>有在途不得回收</strong>：服务端在 revoke 时查在途交易，拒绝时原样返回
      <code>blocked_reason</code>（含在途笔数与金额）。后端分配关系不提供在途字段，
      因此本页不展示也不猜测在途金额。回收不是删除分配记录，而是生成一条审计记录。
    </p>

    <div v-if="!readonly" class="revoke-form">
      <label class="field">
        <span>号源</span>
        <input v-model="revokeForm.source_no" placeholder="如 A-001" />
      </label>
      <label class="field">
        <span>商户号</span>
        <input v-model="revokeForm.mch_no" placeholder="如 M202600001" />
      </label>
      <label class="field">
        <span>场景（留空=不限）</span>
        <input v-model="revokeForm.scene" placeholder="如 被扫" />
      </label>
      <label class="field field--wide">
        <span>回收原因（必填，留档）</span>
        <input v-model="revokeForm.reason" placeholder="如 商户停用，额度回收" />
      </label>
      <button type="button" class="button" :disabled="busy" @click="onRelease">
        {{ busy ? '回收中…' : '确认回收' }}
      </button>
    </div>
    <p v-else class="alloc__readonly">只读浏览：当前会话无写权限，回收入口不出现。</p>

    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="error" class="alert" role="alert">{{ error }}</p>

    <PayDataTable
      :searchable="false"
      :columns="detailColumns"
      :rows="detailRows"
      row-key="row_key"
      :total="detailRows.length"
      :readonly="readonly"
      empty-text="当前没有商户级分配记录，因此没有可回收的额度。先完成分配后才能回收。"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'status'">
          <PayStatusTag :code="String(text)" kind="source" />
        </template>
        <template v-else-if="column.key === 'reclaimable'">
          <template v-if="record['status'] === 'ACTIVE' && !readonly">
            <span class="ok">可回收</span>
            <button type="button" class="link" @click="prefill(record as unknown as AllocationRow)">
              带入表单
            </button>
          </template>
          <span v-else class="muted">{{ record['status'] === 'REVOKED' ? '已回收' : '只读' }}</span>
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel__sub {
  margin: 6px 0 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.panel__hint {
  max-width: 88ch;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.panel__hint strong {
  color: var(--ink-2);
}

.panel__hint code {
  font-family: var(--font-mono);
}

.is-empty {
  color: var(--down);
  font-weight: 600;
}

.ok {
  margin-right: 8px;
  color: var(--up);
}

.muted {
  color: var(--ink-3);
}

.revoke-form {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: flex-end;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 150px;
  color: var(--ink-2);
  font-size: var(--text-label);
}

.field--wide {
  flex: 1 1 220px;
}

.field input {
  min-height: 34px;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: inherit;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.button {
  min-height: 34px;
  padding: 0 14px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
}

.alloc__readonly {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  color: var(--warn);
  font-size: var(--text-label);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.link {
  padding: 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: none;
  border: 0;
  cursor: pointer;
}

.notice {
  padding: 10px 12px;
  margin: 0;
  color: var(--up);
  font-size: var(--text-body);
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.alert {
  padding: 10px 12px;
  margin: 0;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}
</style>
