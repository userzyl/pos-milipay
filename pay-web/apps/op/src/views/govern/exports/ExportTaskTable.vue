<script setup lang="ts">
import { computed } from 'vue'
import {
  PayDataTable,
  PayStatusTag,
  type EmptyScene,
  type PayTableColumn
} from '@pos-web/ui'
import { formatDateTime } from '@pos-web/shared'
import { EXPORT_TYPES, normalizeExportStatus, type ExportTaskRow } from '@/api/export-center'

/**
 * 导出任务列表（需求 §3.12.3）。
 *
 * 后端 ExportAdminController 没有列表端点，所以空态必须说明**接口未就绪**，
 * 不能把"没有数据返回"说成"没有任务"——这是两种完全不同的故障。
 *
 * 状态由后端直出（PENDING / RUNNING / DONE / FAILED），shared 字典已覆盖；
 * 只有 DONE 且有下载权限时才出现下载入口，过期任务不给入口（这是设计）。
 * 哈希与时间用等宽字体：哈希是给人**比对**用的，字形不一致就没法比。
 */
const props = defineProps<{
  rows: readonly ExportTaskRow[]
  total: number
  loading: boolean
  errorText: string
  readonly: boolean
  canDownload: boolean
  busy: boolean
  /** 后端是否提供任务列表端点；false 时空态归因到接口未就绪。 */
  listApiReady: boolean
}>()

const emit = defineEmits<{
  retry: []
  detail: [row: ExportTaskRow]
  download: [row: ExportTaskRow]
}>()

const columns: readonly PayTableColumn[] = [
  { key: 'export_no', title: '任务号', dataIndex: 'export_no', width: 160 },
  { key: 'export_name', title: '导出内容', dataIndex: 'export_name', width: 170 },
  { key: 'export_type', title: '类型', dataIndex: 'export_type', width: 120 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'row_count', title: '行数', dataIndex: 'row_count', width: 90, align: 'right' },
  { key: 'file_hash', title: '文件哈希', dataIndex: 'file_hash', width: 150 },
  { key: 'expire_at', title: '有效期至', dataIndex: 'expire_at', width: 160 },
  { key: 'download_count', title: '下载次数', dataIndex: 'download_count', width: 90, align: 'right' },
  { key: 'operator', title: '导出人', dataIndex: 'operator', width: 110 },
  { key: 'created_at', title: '创建时间', dataIndex: 'created_at', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 140 }
]

const emptyScene = computed<EmptyScene>(() => (props.listApiReady ? 'filtered' : 'notOpened'))
const emptyText = computed(() =>
  props.listApiReady
    ? '当前条件下没有导出任务。任务只在有人提交导出后产生：先在上方选择导出类型并提交，生成完成后才会出现在这里；若刚提交仍为空，请把状态筛选放宽到「全部状态」。'
    : '接口未就绪：后端 ExportAdminController 未提供任务列表端点（GET /v1/admin/export/tasks 不存在），所以这里不会显示任何任务，也不代表没有任务。提交成功后请按返回的任务号查看详情与下载；本页不伪造列表数据。'
)

function typeLabel(code: string): string {
  return EXPORT_TYPES.find((meta) => meta.code === code)?.label ?? code
}

function isDone(row: Record<string, unknown>): boolean {
  return normalizeExportStatus(String(row['status'] ?? '')) === 'DONE'
}
</script>

<template>
  <PayDataTable
    :columns="columns"
    :rows="rows"
    row-key="export_no"
    :total="total"
    :loading="loading"
    :error-text="errorText"
    :readonly="readonly"
    :empty-scene="emptyScene"
    :empty-text="emptyText"
    @retry="emit('retry')"
  >
    <template #bodyCell="{ column, record, text }">
      <template v-if="column.key === 'export_type'">{{ typeLabel(String(text)) }}</template>
      <template v-else-if="column.key === 'status'">
        <PayStatusTag kind="exportTask" :code="normalizeExportStatus(String(record.status ?? ''))" />
      </template>
      <template v-else-if="column.key === 'file_hash'">
        <span class="mono">{{ text }}</span>
      </template>
      <template v-else-if="column.key === 'expire_at'">
        <span class="mono">{{ formatDateTime(String(record.expire_at ?? '')) }}</span>
      </template>
      <template v-else-if="column.key === 'created_at'">
        <span class="mono">{{ formatDateTime(String(record.created_at ?? '')) }}</span>
      </template>
      <template v-else>{{ text }}</template>
    </template>

    <template #actions="{ record }">
      <button
        type="button"
        class="link-button"
        @click="emit('detail', record as unknown as ExportTaskRow)"
      >
        详情
      </button>
      <button
        v-if="canDownload && isDone(record)"
        type="button"
        class="link-button"
        :disabled="busy"
        @click="emit('download', record as unknown as ExportTaskRow)"
      >
        下载
      </button>
    </template>
  </PayDataTable>
</template>

<style scoped>
.mono {
  font-family: var(--font-mono);
  font-size: var(--text-label);
}
</style>
