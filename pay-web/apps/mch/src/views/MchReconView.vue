<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { formatDate } from '@pos-web/shared'
import {
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  downloadMchReconCsv,
  fetchMchReconBatches,
  fetchMchReconDetail,
  type ReconBatch
} from '@/api/mch'
import { saveBlob } from '@/api/download'
import { session } from '@/stores/instance'

/** P-MC-05 对账（mch.recon.read）；列表/详情；下载按钮按白名单隐藏。 */
const auth = session().auth
const canPage = auth.can('mch.recon.read')
const canDetail = auth.can('mch.recon.detail')
const canDownload = auth.can('mch.recon.download')

const { rows, status: listStatus, errorMessage, load } = useList<ReconBatch>(fetchMchReconBatches)
const detail = ref<ReconBatch | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const downloading = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'batch_no', title: '批次号', dataIndex: 'batch_no', width: 180 },
  { key: 'period', title: '账期', dataIndex: 'period', width: 120 },
  { key: 'diff_count', title: '差异数', dataIndex: 'diff_count', width: 100, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '批次号', value: value.batch_no },
    { label: '账期', value: formatDate(value.period) },
    { label: '差异数', value: String(value.diff_count) },
    { label: '状态', value: value.status }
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
    detail.value = await fetchMchReconDetail(String(row['batch_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

async function download(row: Record<string, unknown>): Promise<void> {
  const batchNo = String(row['batch_no'] ?? '')
  actionError.value = ''
  downloading.value = batchNo
  try {
    saveBlob(await downloadMchReconCsv(batchNo), `recon-${batchNo}.csv`)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    downloading.value = ''
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">对账</h1>
      <p class="page__hint">本商户对账批次查询，可逐日核对差异。</p>
    </header>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="对账批次详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="batch_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无对账批次"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="recon"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'period'">{{
          formatDate(String(record.period ?? ''))
        }}</span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button
          v-if="canDownload"
          type="button"
          class="link-button"
          :disabled="downloading === String(record.batch_no)"
          @click="download(record)"
        >
          下载
        </button>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}
</style>
