<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { formatFen, statusLabel } from '@pos-web/shared'
import { PayDataTable, PayQueryForm, type PayTableColumn } from '@pos-web/ui'
import { useListFilter } from '@/composables/useListFilter'
import type { AllocationByMerchant } from '@/api/allocation'

/**
 * 分配视图 · 按商户（视角二，GET /v1/admin/source/allocations/by-merchant）。
 *
 * 后端把 tenant_id 作为**必填**参数：`byMerchant(tenantId, mchNo?)`。
 * 默认值取会话身份里的租户；平台账号可输入目标商户所属租户再查，
 * 绝不写一个固定租户号代替上下文。
 *
 * 后端 VO 不含 mch_name / sp_name，因此这里只展示 tenant_id + mch_no，不臆造名称。
 */
const props = defineProps<{
  rows: readonly AllocationByMerchant[]
  tenantId: string
  loading: boolean
  error: string
}>()

const emit = defineEmits<{ change: [value: string]; retry: [] }>()

const input = ref(props.tenantId)
watch(
  () => props.tenantId,
  (next) => {
    input.value = next
  }
)

const columns: readonly PayTableColumn[] = [
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 100 },
  { key: 'mch_no', title: '商户号', dataIndex: 'mch_no', width: 160 },
  { key: 'source_count', title: '绑定号源', dataIndex: 'source_count', width: 100, align: 'right' },
  {
    key: 'allocated_total_display',
    title: '额度合计',
    dataIndex: 'allocated_total_display',
    width: 140,
    align: 'right'
  },
  { key: 'used_total_display', title: '已用合计', dataIndex: 'used_total_display', width: 140, align: 'right' }
]

/**
 * 列表筛选（关键字）。
 *
 * 按商户看分配时，一个租户下可能有上百个商户 —— 没搜索只能翻页找。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter(
  computed(() => props.rows),
  { searchable: (row) => [row.mch_no, row.tenant_id] }
)

const displayRows = computed(() =>
  visibleRows.value.map((row) => ({
    ...row,
    allocated_total_display: formatFen(row.allocated_total_fen),
    used_total_display: formatFen(row.used_total_fen)
  }))
)

function submit(): void {
  const next = input.value.trim()
  if (next !== props.tenantId.trim()) emit('change', next)
}
</script>

<template>
  <section class="panel">
    <form class="tenant" @submit.prevent="submit">
      <label class="tenant__field">
        <span>租户号（必填）</span>
        <input v-model="input" placeholder="从会话上下文或商户档案取得，如 t200" />
      </label>
      <button type="submit" class="button" :disabled="loading || input.trim() === ''">
        {{ loading ? '查询中…' : '按租户查询' }}
      </button>
      <span class="tenant__hint">后端按 tenant_id 精确过滤；平台账号请填目标商户所属租户。</span>
    </form>

    <p v-if="error" class="alert" role="alert">
      {{ error }}
      <button type="button" class="link" @click="emit('retry')">重试</button>
    </p>

    <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="商户号 / 租户"
          aria-label="按商户号或租户搜索"
        />
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="panel__empty">当前没有匹配的商户。可以清空关键字重试。</p>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="displayRows"
      row-key="key"
      :total="displayRows.length"
      empty-text="该租户下还没有分配关系。请确认租户号来自商户档案，而不是登录账号所属租户。"
      @retry="emit('retry')"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'source_count'">
          <div class="sources">
            <span class="sources__count">{{ text }} 个</span>
            <ul class="sources__list">
              <li v-for="item in (record['sources'] as AllocationByMerchant['sources'])" :key="`${item.source_no}-${item.scene ?? 'ALL'}`">
                <span class="sources__no">{{ item.source_no }}</span>
                <span class="sources__scene">{{ item.scene ?? '不限场景' }}</span>
                <span class="sources__quota">{{ formatFen(item.allocated_fen) }}</span>
                <span class="sources__used">已用 {{ formatFen(item.used_fen) }}</span>
                <span class="sources__status">{{ statusLabel('sourceStatus', item.status) }}</span>
              </li>
            </ul>
          </div>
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
  padding-top: 4px;
}

.tenant {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: flex-end;
}

.tenant__field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 220px;
  color: var(--ink-2);
  font-size: var(--text-label);
}

.tenant__field input {
  min-height: 34px;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: var(--font-mono);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.tenant__hint {
  align-self: center;
  max-width: 52ch;
  color: var(--ink-3);
  font-size: var(--text-label);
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

.alert {
  padding: 10px 12px;
  margin: 0;
  color: var(--down);
  font-size: var(--text-label);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.link {
  padding: 0 4px;
  color: var(--accent);
  font-family: inherit;
  font-size: inherit;
  background: none;
  border: 0;
  cursor: pointer;
}

.sources {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.sources__count {
  color: var(--ink-1);
  font-variant-numeric: tabular-nums;
}

.sources__list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.sources__list li {
  display: flex;
  gap: 8px;
  align-items: baseline;
  font-size: 11px;
}

.sources__no {
  min-width: 56px;
  color: var(--ink-2);
  font-family: var(--font-mono);
}

.sources__scene {
  min-width: 72px;
  color: var(--ink-3);
}

.sources__quota {
  color: var(--ink-1);
  font-variant-numeric: tabular-nums;
}

.sources__used,
.sources__status {
  color: var(--ink-3);
}
</style>
