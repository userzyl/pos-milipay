<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useList } from '@pos-web/access'
import { PayDataTable, PayPageState, PayStatStrip, PayStatusTag, type PayStatItem, type PayTableColumn } from '@pos-web/ui'
import { fetchPartnerSourceAllocation, type PartnerSourceAllocation } from '@/api/partner'
import { session } from '@/stores/instance'

/**
 * P-SP-13 号源分配视图（需求 §4.10.4、§18.1「号源分配视图（自家）」）。
 *
 * 只展示本服务商名下号源与分配额度；成本、凭证、路由规则不出现。
 * 数据来自 GET /v1/partner/source-allocation（按登录租户过滤）。
 */
const auth = session().auth
const canRead = auth.can('sp.source.alloc')

const { rows, status, errorMessage, load } = useList<PartnerSourceAllocation>(
  fetchPartnerSourceAllocation
)

const columns: readonly PayTableColumn[] = [
  { key: 'source_no', title: '号源号', dataIndex: 'source_no', width: 170 },
  { key: 'source_name', title: '号源名称', dataIndex: 'source_name', width: 170 },
  { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 100 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'allocated_merchant_count', title: '已分配商户', dataIndex: 'allocated_merchant_count', width: 110, align: 'right' },
  { key: 'allocated_fen', title: '已分配额度（分）', dataIndex: 'allocated_fen', width: 130, align: 'right' },
  { key: 'used_fen', title: '已使用（分）', dataIndex: 'used_fen', width: 120, align: 'right' },
  { key: 'remaining_fen', title: '剩余可分配（分）', dataIndex: 'remaining_fen', width: 140, align: 'right' }
]

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const allocated = all.reduce((sum, item) => sum + item.allocated_fen, 0)
  const remaining = all.reduce((sum, item) => sum + item.remaining_fen, 0)
  return [
    { label: '名下号源', value: String(all.length), unit: '个' },
    { label: '已分配额度', value: String(allocated), unit: '分' },
    { label: '剩余可分配', value: String(remaining), unit: '分' }
  ]
})

const tableState = computed(() => (canRead ? status.value : 'forbidden'))

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">号源分配</h1>
      <p class="page__hint">
        只展示本服务商名下号源与分配额度；成本、凭证与路由规则不在此页出现。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有查看号源分配的权限。请联系服务商管理员开通「号源分配」权限。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="分配概览" />
      <PayDataTable
        :columns="columns"
        :rows="rows"
        row-key="source_no"
        :total="rows.length"
        :state="tableState"
        :loading="status === 'loading'"
        :error-text="errorMessage"
        empty-text="名下暂无号源或尚未产生分配"
        empty-art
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
      </PayDataTable>
    </template>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}
</style>
