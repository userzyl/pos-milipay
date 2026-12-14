<script setup lang="ts">
import { PayDataTable, type PayTableColumn } from '@pos-web/ui'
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
  <PayDataTable
    :columns="columns"
    :rows="props.rows"
    row-key="credential_no"
    :total="props.rows.length"
    :loading="props.loading"
    :error-text="props.errorText"
    empty-scene="filtered"
    empty-text="当前条件下没有凭证记录。号源开通后才会生成凭证；若刚开通仍为空，请检查渠道授权是否已完成。"
    @retry="emit('retry')"
  >
    <template #bodyCell="{ column, record, text }">
      <template v-if="column.key === 'credential_type'">
        {{ CREDENTIAL_TYPE_LABEL[String(record.credential_type ?? '')] ?? text }}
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
          {{ CREDENTIAL_STATUS_LABEL[String(record.status ?? '')] ?? text }}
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
