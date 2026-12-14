<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { resolveStatus } from '@pos-web/shared'
import {
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  fetchPartnerSourceDetail,
  fetchPartnerSources,
  type PartnerSourceView
} from '@/api/partner'
import { session } from '@/stores/instance'

/** P-SP-03 我的号源（sp.source.read）；只看本租户归属，不返回成本。 */
const auth = session().auth
const canPage = auth.can('sp.source.read')
const canDetail = auth.can('sp.source.detail')

const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<PartnerSourceView>(fetchPartnerSources)
const detail = ref<PartnerSourceView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'source_no', title: '号源号', dataIndex: 'source_no', width: 170 },
  { key: 'source_name', title: '号源名称', dataIndex: 'source_name', width: 170 },
  { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 100 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'remain_quota', title: '剩余额度', dataIndex: 'remain_quota', width: 110, align: 'right' },
  { key: 'health_score', title: '健康分', dataIndex: 'health_score', width: 90, align: 'right' },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '号源号', value: value.source_no },
    { label: '号源名称', value: value.source_name },
    { label: '渠道', value: value.channel_code },
    { label: '状态', value: resolveStatus('source', value.status).label },
    { label: '剩余额度', value: value.remain_quota === null ? '—' : String(value.remain_quota) },
    { label: '健康分', value: value.health_score === null ? '—' : String(value.health_score) }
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
    detail.value = await fetchPartnerSourceDetail(String(row['source_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">我的号源</h1>
      <p class="page__hint">只展示本租户归属号源；成本价、成本版本与路由规则不显示。</p>
    </header>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="号源详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="source_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无号源"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="source"
          :code="String(record.status ?? '')"
        />
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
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
