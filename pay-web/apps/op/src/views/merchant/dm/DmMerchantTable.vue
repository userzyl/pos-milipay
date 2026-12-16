<script setup lang="ts">
import { displayValue } from '@pos-web/shared'
import {PayDataTable, PayStatusTag   } from '@pos-web/ui'
import type { PayTableColumn } from '@pos-web/ui'

/**
 * 直连商户列表区（`DirectMerchantsView` 子组件）。
 *
 * 抽出来是为了让主文件守住 H5（≤300 行）：列表列定义、行内动作与五态文案
 * 加起来约 80 行，与取数/权限/抽屉编排混在一处必然超限。
 *
 * 责任边界：本组件不取数、不判权限结果——只接收 `canDetail/canUpdate/canTerminate`
 * 三个布尔值（父组件已用 `auth.can()` 算好），无权限的动作**不出现**（H4）。
 */
defineProps<{
  columns: readonly PayTableColumn[]
  rows: readonly unknown[]
  total: number
  page: number
  pageSize: number
  loading: boolean
  state: 'loading' | 'ready' | 'empty' | 'error' | 'forbidden' | 'readonly'
  errorText: string
  canDetail: boolean
  canUpdate: boolean
  canTerminate: boolean
  /** 是否可看/改渠道接入配置（AppID/密钥/证书/回调）。 */
  canChannelConfig: boolean
}>()

const emit = defineEmits<{
  retry: []
  'page-change': [page: number, pageSize: number]
  detail: [record: Record<string, unknown>]
  edit: [record: Record<string, unknown>]
  terminate: [record: Record<string, unknown>]
  'channel-config': [record: Record<string, unknown>]
}>()
</script>

<template>
  <PayDataTable
    :columns="columns"
    :rows="rows"
    row-key="mch_no"
    :state="state"
    :loading="loading"
    :error-text="errorText"
    empty-text="当前筛选条件下没有直连商户。直连商户只能由平台代建（不提供自助注册），建档入口在页头「建档」。"
    empty-art
    :total="total"
    :page="page"
    :page-size="pageSize"
    @retry="emit('retry')"
    @page-change="(next: number, size: number) => emit('page-change', next, size)"
  >
    <template #bodyCell="{ column, record }">
      <PayStatusTag
        v-if="column.key === 'status'"
        kind="merchant"
        :code="String(record.status ?? '')"
      />
      <span v-else-if="column.key === 'combine_pay_enabled'">
        {{ Number(record.combine_pay_enabled) === 1 ? '是' : '否' }}
      </span>
        <span v-else>{{ displayValue(record[column.key]) }}</span>
    </template>

    <template #actions="{ record }">
      <button v-if="canDetail" type="button" class="link-button" @click="emit('detail', record)">
        详情
      </button>
      <button v-if="canUpdate" type="button" class="link-button" @click="emit('edit', record)">
        编辑
      </button>
      <!--
        「渠道配置」放在「详情」之后、「编辑」之前：
        它是商家能不能收款的先决条件（没有 AppID/密钥就发不起支付），
        比"改名称"更常被用到，值得靠前。
      -->
      <button
        v-if="canChannelConfig"
        type="button"
        class="link-button"
        @click="emit('channel-config', record)"
      >
        渠道配置
      </button>
      <button
        v-if="canTerminate"
        type="button"
        class="link-button"
        @click="emit('terminate', record)"
      >
        停用/注销
      </button>
    </template>
  </PayDataTable>
</template>
