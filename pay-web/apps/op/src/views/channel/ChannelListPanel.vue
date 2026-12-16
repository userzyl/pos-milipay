<script setup lang="ts">
import { displayValue, statusLabel } from '@pos-web/shared'
import { computed, ref } from 'vue'
import type { ListStatus } from '@pos-web/access'
import {DictText,
  PayDataTable,
  PayDrawer,
  PayPageState,
  PayStatusTag,
  type PayTableColumn
  } from '@pos-web/ui'
import { fetchChannelDetail, type ChannelView } from '@/api/channel'
import { session } from '@/stores/instance'

/**
 * 渠道列表页签：查询、详情、上下线。
 *
 * 两处 V7 修正：
 * 1. **状态列中文化**（诊断 §2.2）：列表接口返回 `ENABLED/DISABLED`，
 *    而状态字典 `channel` 定义的是 `ONLINE/OFFLINE/MAINTAIN`。这是数据与字典
 *    不一致的既有缺陷——在**页面层**做归一（不改后端契约、不改字典），
 *    未知码原样显示（`PayStatusTag` 的兜底行为），绝不映射成"失败"。
 * 2. **行内动作分级**（规范 §5.5）：第 1 个「详情」= 主操作，
 *    第 2 个「编辑」= 最高频业务动作；危险操作（下线）不进列表行。
 *    风险动作必须从详情进入，避免与安全动作同权重。
 */
const props = defineProps<{
  rows: readonly ChannelView[]
  status: ListStatus
  errorMessage: string
}>()

const emit = defineEmits<{ refresh: []; notify: [message: string]; edit: [channelCode: string] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('channel.channel.read')
const canDetail = auth.can('channel.channel.detail')
const canEdit = auth.can('channel.channel.create') && !readonly

const detail = ref<ChannelView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? props.status : 'forbidden'))

/**
 * 状态码归一：上游 `ENABLED/DISABLED` → 字典的 `ONLINE/OFFLINE`。
 * 已知值映射，未知值透传（`resolveStatus` 会原样显示码值）。
 */
const STATUS_ALIAS: Readonly<Record<string, string>> = {
  ENABLED: 'ONLINE',
  DISABLED: 'OFFLINE',
  ENABLE: 'ONLINE',
  DISABLE: 'OFFLINE'
}

function normalizeStatus(code: string): string {
  return STATUS_ALIAS[code] ?? code
}

const columns: readonly PayTableColumn[] = [
  { key: 'channel_code', title: '渠道编码', dataIndex: 'channel_code', width: 120, priority: 1 },
  { key: 'channel_name', title: '渠道名称', dataIndex: 'channel_name', width: 140, priority: 1 },
  { key: 'channel_type', title: '类型', dataIndex: 'channel_type', width: 90, priority: 3 },
  { key: 'access_mode', title: '接入模式', dataIndex: 'access_mode', width: 100, priority: 3 },
  { key: 'adapter_ready', title: '适配器', dataIndex: 'adapter_ready', width: 100, priority: 3 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90, priority: 2 },
  { key: 'source_count', title: '号源数', dataIndex: 'source_count', width: 80, align: 'right', priority: 2 },
  { key: 'online_source_count', title: '在线号源', dataIndex: 'online_source_count', width: 90, align: 'right', priority: 2 },
  { key: 'success_rate_bp', title: '近 1h 成功率', dataIndex: 'success_rate_bp', width: 110, align: 'right', priority: 2 },
  { key: 'maintain_window', title: '维护窗口', dataIndex: 'maintain_window', width: 140, priority: 3 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 120, priority: 1 }
]

/** 详情字段：状态也用归一后的值，避免同一页两处显示不同码。 */
const detailItems = computed<readonly { label: string; value: string }[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '渠道编码', value: value.channel_code },
    { label: '渠道名称', value: value.channel_name },
    { label: '类型', value: statusLabel('channelType', value.channel_type as string | null) },
    { label: '接入模式', value: value.access_mode === 'TRANSIT' ? '上游转接' : '直签' },
    { label: '适配器', value: value.adapter_ready ? '已实现' : '未实现（禁止新建号源）' },
    { label: '状态', value: normalizeStatus(value.status) },
    { label: '号源数 / 在线', value: `${value.source_count ?? 0} / ${value.online_source_count ?? 0}` },
    {
      label: '近 1h 成功率',
      value:
        value.success_rate_bp == null ? '—' : `${(value.success_rate_bp / 100).toFixed(2)}%`
    },
    { label: '接口配置版本', value: value.api_version || '—' },
    { label: '证书最早到期', value: value.cert_expire_date || '—' },
    { label: '维护窗口', value: value.maintain_window || '—' },
    { label: '归属通道商', value: value.merchant_no || '—' },
    { label: '排序', value: displayValue(value.sort_no) }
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
    detail.value = await fetchChannelDetail(String(row['channel_code'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}
</script>

<template>
  <div class="channel-list">
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="props.rows"
      row-key="channel_code"
      :state="tableState"
      :loading="props.status === 'loading'"
      :error-text="props.errorMessage"
      empty-text="暂无渠道"
      empty-art
      @retry="emit('refresh')"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="channel"
          :code="normalizeStatus(String(record.status ?? ''))"
        />
        <span v-else-if="column.key === 'channel_code'" class="channel-list__code">
          {{ record.channel_code }}
        </span>
        <span v-else-if="column.key === 'access_mode'">
          {{ record.access_mode === 'TRANSIT' ? '上游转接' : '直签' }}
        </span>
        <span v-else-if="column.key === 'adapter_ready'">
          <span
            class="channel-list__flag"
            :class="record.adapter_ready ? 'is-ok' : 'is-warn'"
          >
            {{ record.adapter_ready ? '已实现' : '未实现' }}
          </span>
        </span>
        <span v-else-if="column.key === 'success_rate_bp'" class="channel-list__num">
          {{ record.success_rate_bp == null ? '—' : `${(Number(record.success_rate_bp) / 100).toFixed(2)}%` }}
        </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
                <DictText
          v-else-if="column.key === 'channel_type'"
          kind="channelType"
          :code="record['channel_type'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>

      <template #actions="{ record }">
        <div class="channel-list__actions">
          <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
            详情
          </button>
          <button
            v-if="canEdit"
            type="button"
            class="link-button"
            @click="emit('edit', String(record.channel_code ?? ''))"
          >
            编辑
          </button>
        </div>
      </template>
    </PayDataTable>

    <!-- 详情抽屉：用 PayDrawer 包一层 PayPageState 处理加载/错态 -->
    <PayDrawer
      :open="detail !== null || detailLoading"
      title="渠道详情"
      :subtitle="detail ? String(detail.channel_name ?? '') : ''"
      width="md"
      @close="detail = null"
    >
      <PayPageState v-if="detailLoading" state="loading" title="加载中" />
      <dl v-else-if="detail" class="channel-detail">
        <div v-for="item in detailItems" :key="item.label" class="channel-detail__row">
          <dt class="channel-detail__label">{{ item.label }}</dt>
          <dd class="channel-detail__value">{{ item.value }}</dd>
        </div>
      </dl>
    </PayDrawer>
  </div>
</template>

<style scoped>
.channel-list__code {
  color: var(--ink-1);
  font-family: var(--font-mono);
  font-size: var(--text-label-sm);
}

.channel-list__num {
  font-variant-numeric: tabular-nums;
}

/* 适配器标记：色 + 文字双通道（未实现用 warn 软底，不用红——它不是错误） */
.channel-list__flag {
  display: inline-flex;
  padding: 0 6px;
  font-size: var(--text-micro);
  font-weight: var(--weight-medium);
  line-height: 18px;
  border-radius: var(--radius-xs);
}

.channel-list__flag.is-ok {
  color: var(--ink-2);
  background: var(--surface-2);
}

.channel-list__flag.is-warn {
  color: var(--warn);
  background: var(--warn-soft);
}

/* 行内动作：最多 2 个，间距 12px，不用分隔符 */
.channel-list__actions {
  display: flex;
  gap: 12px;
  align-items: center;
}

/* 详情：双列键值，标签列 96px 固定，避免长标签把值挤成多行 */
.channel-detail {
  display: grid;
  gap: 2px;
  margin: 0;
}

.channel-detail__row {
  display: grid;
  gap: var(--space-4);
  grid-template-columns: 96px minmax(0, 1fr);
  padding: 6px 8px;
  border-radius: var(--radius-xs);
  transition: background-color var(--dur-fast) var(--ease-out);
}

.channel-detail__row:hover {
  background: var(--surface-2);
}

.channel-detail__label {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.channel-detail__value {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body-sm);
  overflow-wrap: anywhere;
}

@media (prefers-reduced-motion: reduce) {
  .channel-detail__row {
    transition: none;
  }
}
</style>
