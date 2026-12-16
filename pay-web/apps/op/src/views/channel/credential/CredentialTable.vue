<script setup lang="ts">
import { computed } from 'vue'
import { PayDataTable, PayQueryForm, type PayTableColumn } from '@pos-web/ui'
import { useListFilter } from '@/composables/useListFilter'
import {
  CREDENTIAL_STATUS_LABEL,
  CREDENTIAL_TYPE_LABEL,
  daysUntil,
  warnTierText,
  type CredentialRow
} from '@/api/credential'

/**
 * 凭证台账表格（`CredentialsView` 子组件，需求 §4.12）。
 *
 * 「序列号」列只显末 4 位——不是显示时截断，而是**服务端就只回末 4 位**。
 * 这一点必须在这里写清，否则后来者会以为"前端截断了，那我把截断去掉就能看全"。
 *
 * 「到期预警」给出天数而非只标红：运营要据此排轮换窗口，
 * "已过期"和"还有 5 天"的处理紧迫度完全不同。
 */
const props = defineProps<{
  rows: readonly CredentialRow[]
  loading: boolean
  errorText: string
  busy: boolean
  canActivate: boolean
}>()

const emit = defineEmits<{
  retry: []
  activate: [row: CredentialRow]
}>()

/**
 * 列表筛选（关键字 + 状态）。
 *
 * 凭证台账是"该换证书了没"的依据，运营会按到期预警来筛。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter(
  computed(() => props.rows),
  {
    searchable: (row) => [row.credential_no, row.channel_name, row.source_no, row.serial_mask],
    statusOf: (row) => row.status,
    statusOptions: ['ACTIVE', 'EXPIRING', 'EXPIRED', 'REVOKED']
  }
)

const columns: readonly PayTableColumn[] = [
  { key: 'credential_no', title: '凭证编号', dataIndex: 'credential_no', width: 140 },
  { key: 'credential_type', title: '类型', dataIndex: 'credential_type', width: 120 },
  { key: 'channel_name', title: '渠道', dataIndex: 'channel_name', width: 110 },
  { key: 'source_no', title: '号源', dataIndex: 'source_no', width: 100 },
  { key: 'serial_mask', title: '序列号（末 4 位）', dataIndex: 'serial_mask', width: 150 },
  { key: 'expire_date', title: '到期日', dataIndex: 'expire_date', width: 120 },
  { key: 'warn', title: '到期预警', dataIndex: 'warn', width: 140 },
  { key: 'version', title: '版本', dataIndex: 'version', width: 70, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 }
]

function warnOf(row: CredentialRow): { label: string; tone: string } {
  return warnTierText(daysUntil(row.expire_date))
}
</script>

<template>
  <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="凭证编号 / 渠道 / 号源 / 序列号末 4 位"
          aria-label="按凭证编号、渠道、号源或序列号搜索"
        />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status" aria-label="按状态筛选">
          <option value="">全部状态</option>
          <option value="ACTIVE">启用</option>
          <option value="EXPIRING">即将到期</option>
          <option value="EXPIRED">已过期</option>
          <option value="REVOKED">已吊销</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="cred-table__empty">当前没有匹配的凭证。可以清空关键字或放宽状态条件。</p>

    <PayDataTable
      :searchable="false"
    :columns="columns"
    :rows="visibleRows"
    row-key="credential_no"
    :total="visibleRows.length"
    :loading="props.loading"
    :error-text="props.errorText"
    empty-scene="filtered"
    empty-text="当前条件下没有凭证记录。号源开通后才会生成凭证；若刚开通仍为空，请检查渠道授权是否已完成。"
    @retry="emit('retry')"
  >
    <template #bodyCell="{ column, record, text }">
      <template v-if="column.key === 'credential_type'">
        {{ CREDENTIAL_TYPE_LABEL[String(record.credential_type ?? '')] ?? '未知类型' }}
      </template>
      <template v-else-if="column.key === 'serial_mask'">
        <span class="mono">{{ text }}</span>
      </template>
      <template v-else-if="column.key === 'warn'">
        <span :class="`warn is-${warnOf(record as unknown as CredentialRow).tone}`">
          {{ warnOf(record as unknown as CredentialRow).label }}
        </span>
      </template>
      <template v-else-if="column.key === 'status'">
        <span :class="`status is-${String(record.status ?? '').toLowerCase().replace(/_/g, '-')}`">
          {{ CREDENTIAL_STATUS_LABEL[String(record.status ?? '')] ?? '未知状态' }}
        </span>
      </template>
      <template v-else>{{ text }}</template>
    </template>

    <template #actions="{ record }">
      <button
        v-if="props.canActivate && String(record.status) === 'PENDING_ACTIVATE'"
        type="button"
        class="link-button"
        :disabled="props.busy"
        @click="emit('activate', record as unknown as CredentialRow)"
      >
        激活
      </button>
    </template>
  </PayDataTable>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: var(--text-label);
}

.warn.is-down,
.status.is-expired {
  color: var(--down);
  font-weight: 600;
}

.warn.is-warn,
.status.is-expiring {
  color: var(--warn);
  font-weight: 600;
}

.warn.is-neutral,
.status.is-pending-activate {
  color: var(--ink-3);
}

.status.is-active {
  color: var(--up);
}

.link-button {
  padding: 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label);
  background: none;
  border: 0;
  cursor: pointer;
}

.link-button:disabled {
  color: var(--ink-4);
  cursor: not-allowed;
}
</style>
