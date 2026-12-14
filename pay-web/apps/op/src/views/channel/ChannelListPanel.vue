<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ListStatus } from '@pos-web/access'
import {
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn
} from '@pos-web/ui'
import { fetchChannelDetail, type ChannelView } from '@/api/channel'
import { session } from '@/stores/instance'

/** 渠道列表页签：查询、详情、上下线。 */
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

const columns: readonly PayTableColumn[] = [
  { key: 'channel_code', title: '渠道编码', dataIndex: 'channel_code', width: 120 },
  { key: 'channel_name', title: '渠道名称', dataIndex: 'channel_name', width: 140 },
  { key: 'channel_type', title: '类型', dataIndex: 'channel_type', width: 90 },
  { key: 'access_mode', title: '接入模式', dataIndex: 'access_mode', width: 100 },
  { key: 'adapter_ready', title: '适配器', dataIndex: 'adapter_ready', width: 100 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'source_count', title: '号源数', dataIndex: 'source_count', width: 80, align: 'right' },
  { key: 'online_source_count', title: '在线号源', dataIndex: 'online_source_count', width: 90, align: 'right' },
  { key: 'success_rate_bp', title: '近 1h 成功率', dataIndex: 'success_rate_bp', width: 110, align: 'right' },
  { key: 'maintain_window', title: '维护窗口', dataIndex: 'maintain_window', width: 140 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 240 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '渠道编码', value: value.channel_code },
    { label: '渠道名称', value: value.channel_name },
    { label: '类型', value: value.channel_type || '—' },
    { label: '接入模式', value: value.access_mode === 'TRANSIT' ? '上游转接' : '直签' },
    { label: '适配器', value: value.adapter_ready ? '已实现' : '未实现（禁止新建号源）' },
    { label: '状态', value: value.status },
    { label: '号源数 / 在线', value: `${value.source_count ?? 0} / ${value.online_source_count ?? 0}` },
    { label: '近 1h 成功率', value: value.success_rate_bp == null ? '—' : `${(value.success_rate_bp / 100).toFixed(2)}%` },
    { label: '接口配置版本', value: value.api_version || '—' },
    { label: '证书最早到期', value: value.cert_expire_date || '—' },
    { label: '维护窗口', value: value.maintain_window || '—' },
    { label: '归属通道商', value: value.merchant_no || '—' },
    { label: '排序', value: String(value.sort_no) }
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
  <div class="pane">
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="渠道详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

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
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'access_mode'">
          {{ record.access_mode === 'TRANSIT' ? '上游转接' : '直签' }}
        </span>
        <span v-else-if="column.key === 'adapter_ready'">
          {{ record.adapter_ready ? '已实现' : '未实现' }}
        </span>
        <span v-else-if="column.key === 'success_rate_bp'">
          {{ record.success_rate_bp == null ? '—' : `${(Number(record.success_rate_bp) / 100).toFixed(2)}%` }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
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
      </template>
    </PayDataTable>
  </div>
</template>

<style scoped>
.pane {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 14px;
}

</style>
