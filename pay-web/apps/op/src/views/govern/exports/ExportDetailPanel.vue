<script setup lang="ts">
import { computed } from 'vue'
import { formatDateTime } from '@pos-web/shared'
import { PayDetailPanel, type PayDetailItem } from '@pos-web/ui'
import { EXPORT_TYPES, type ExportTaskRow } from '@/api/export-center'

/**
 * 导出任务详情（需求 §3.12.3）。
 *
 * 详情存在的理由是把列表里被截断的信息展开：完整筛选快照、完整哈希、完整水印。
 * 但后端 ExportTaskVo 目前只返回 exportNo / exportType / filterJson / rowCnt /
 * status / createdBy / createdAt / finishedAt，不含哈希、有效期、下载次数、水印。
 * 这些字段缺失时明确标注为契约缺口，不拿"尚未生成"冒充"后端没给"。
 */
const props = defineProps<{ row: ExportTaskRow }>()
const emit = defineEmits<{ close: [] }>()

const items = computed<readonly PayDetailItem[]>(() => {
  const row = props.row
  const missing = (label: string): string =>
    row.status === 'DONE' ? `后端详情未返回该字段（契约缺口：${label}）` : '尚未生成（任务未完成）'
  return [
    { label: '任务号', value: row.export_no },
    {
      label: '导出类型',
      value: EXPORT_TYPES.find((meta) => meta.code === row.export_type)?.label ?? row.export_type
    },
    { label: '筛选快照', value: row.filter_snapshot || '后端未返回 filterJson' },
    { label: '文件哈希', value: row.file_hash ?? missing('fileHash') },
    { label: '有效期至', value: row.expire_at ? formatDateTime(row.expire_at) : missing('expireAt') },
    {
      label: '下载次数',
      value: row.download_count > 0 ? `${row.download_count} 次` : '后端详情未提供该字段'
    },
    { label: '水印', value: row.watermark || missing('watermark') },
    { label: '导出人', value: row.operator },
    { label: '创建时间', value: formatDateTime(row.created_at) }
  ]
})
</script>

<template>
  <PayDetailPanel title="导出任务详情" :items="items" @close="emit('close')" />
</template>
