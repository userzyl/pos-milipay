<script setup lang="ts">
import { formatDateTime } from '@pos-web/shared'
import { PayDataTable, type PayTableColumn } from '@pos-web/ui'
import type { InTransitItem } from '@/api/deactivate'

/**
 * 在途逐笔确认（`DeactivateView` 子组件，需求 §5.5）。
 *
 * 这一块最容易做错，所以把"为什么不能整体勾选"直接写在界面上：
 * **整体勾选会把"没看过"记成"已处置"**。逐笔确认的价值不是多几次点击，
 * 而是每一笔都有具体的人认领——停用后这笔钱到了，才有人接。
 *
 * 同时要写清：停用**不以在途清零为前置**。否则运营会等一笔永久未知，
 * 而停用永远做不成。
 */
const props = defineProps<{
  items: readonly InTransitItem[]
  confirmedSet: ReadonlySet<string>
  readonly: boolean
  pending: boolean
  handoverDone: boolean
}>()

const emit = defineEmits<{
  toggle: [itemNo: string]
  'update:handoverDone': [value: boolean]
}>()

const columns: readonly PayTableColumn[] = [
  { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', width: 170 },
  { key: 'amount_display', title: '金额', dataIndex: 'amount_display', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'created_at', title: '创建时间', dataIndex: 'created_at', width: 160 },
  { key: 'confirm', title: '归属人确认', dataIndex: 'confirm', width: 150 }
]
</script>

<template>
  <section class="card">
    <h2 class="card__title">在途逐笔确认（{{ props.confirmedSet.size }}/{{ props.items.length }}）</h2>
    <p class="card__note">
      停用不以在途清零为前置，但<strong>每一笔必须有归属人</strong>。
      逐笔确认而非整体勾选：整体勾选会把"没看过"记成"已处置"。
    </p>

    <PayDataTable
      :columns="columns"
      :rows="props.items"
      row-key="item_no"
      :total="props.items.length"
      empty-scene="noData"
      empty-text="这张停用单没有在途单据。可以继续推进到承接人指定环节——停用不以清零为前置，无在途属于正常情形。"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'confirm'">
          <button
            type="button"
            class="link-button"
            :disabled="props.readonly || !props.pending"
            @click="emit('toggle', String(record.item_no))"
          >
            {{
              props.confirmedSet.has(String(record.item_no))
                ? '已确认（点此撤销）'
                : '确认归属人'
            }}
          </button>
        </template>
        <template v-else-if="column.key === 'created_at'">
          {{ formatDateTime(record['created_at'] as string) }}
        </template>
        <template v-else-if="column.key === 'amount_display'">
          <span class="tabular">{{ text }}</span>
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>

    <label class="handover">
      <input
        :checked="props.handoverDone"
        type="checkbox"
        :disabled="props.readonly"
        @change="emit('update:handoverDone', ($event.target as HTMLInputElement).checked)"
      />
      <span>
        退款、对账、结算、分润四项已各有承接岗位（停用后仍可执行这些能力，但必须有明确承接人）
      </span>
    </label>
  </section>
</template>

<style scoped>
.card {
  padding: 16px 18px;
  margin-bottom: 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.card__title {
  margin: 0 0 8px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.card__note {
  margin: 0 0 12px;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.handover {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  padding: 10px 12px;
  margin-top: 12px;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.6;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.handover input {
  margin-top: 2px;
  flex-shrink: 0;
}

.tabular {
  font-variant-numeric: tabular-nums;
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
