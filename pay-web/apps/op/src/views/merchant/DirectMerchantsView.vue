<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import {
  PayDetailPanel,
  PayQueryForm,
  PayStatStrip,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import { statusLabel } from '@pos-web/shared'
import { fetchAdminDirectDetail, fetchAdminDirects, type DirectMchView } from '@/api/merchant'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'
import DmCreateWizard from './dm/DmCreateWizard.vue'
import DmEditPanel from './dm/DmEditPanel.vue'
import DmChannelConfigPanel from './dm/DmChannelConfigPanel.vue'
import DmDeactivatePanel from './dm/DmDeactivatePanel.vue'
import DmMerchantTable from './dm/DmMerchantTable.vue'

/**
 * P-OP-04 直连商户（需求 §7.1）。
 *
 * 本文件是**薄壳**：只做取数、权限判定、把动作转交子组件。
 * 为什么拆成三块而不是一个长页面：建档、变更（五类字段边界不同）、
 * 终止（停用作业单 + 注销前置）回答的是三个不同问题，混在一屏必然超长（H5）。
 * 后端无 dm/sign 等端点，不可用步骤按 L3515 已从向导中收敛。
 *
 * 权限只做减法（H4）：无 `dm.mch.create` 就没有「建档」按钮，
 * 无 `dm.mch.update` 就没有「编辑」文字链——不出现"点了报 403"的入口。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('merchant.direct.read')
const canDetail = auth.can('merchant.direct.detail')
const canCreate = auth.can('dm.mch.create') && !readonly
const canUpdate = auth.can('dm.mch.update') && !readonly
const canDeactivate = auth.can('dm.mch.deactivate') && !readonly
const canClose = auth.can('dm.mch.close') && !readonly
const canTerminate = canDeactivate || canClose

/*
 * 渠道接入配置的权限。
 *
 * 与「详情」分开：凭据含密钥，读要 `channel.secret.read`、写要 `channel.secret.write`。
 * 「能看详情」不等于「能看密钥」—— 这是刻意的收紧。
 */
const canReadSecret = auth.can('channel.secret.read')
const canWriteSecret = auth.can('channel.secret.write') && !readonly
const canChannelConfig = canReadSecret || canWriteSecret

/** 有任一动作才渲染「操作」列；否则整列不出现（H4）。 */
const canAnyAction = computed(
  () => canDetail || canUpdate || canTerminate || canChannelConfig
)

const filters = reactive({ status: '', keyword: '' })
const {
  rows,
  status: listStatus,
  errorMessage,
  total,
  page,
  pageSize,
  load,
  search,
  reset,
  setPage
} = usePagedList<DirectMchView>(fetchAdminDirects)

const detail = ref<DirectMchView | null>(null)
/** 渠道配置弹窗的目标商户。null = 弹窗关闭。 */
const configTarget = ref<{ mch_no: string; mch_name: string; channel_code: string } | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const notice = ref('')

const wizardOpen = ref(false)
const editTarget = ref<DirectMchView | null>(null)
const terminateTarget = ref<DirectMchView | null>(null)

/** 无页面权限时整块表格走 forbidden；正常导航路径下入口已不出现。 */
const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const active = all.filter((row) => row.status === 'ACTIVE').length
  const pending = all.filter(
    (row) => row.status === 'PENDING_SIGN' || row.status === 'SIGNED'
  ).length
  const stopped = all.filter((row) => row.status === 'SUSPENDED' || row.status === 'CLEARED').length
  return [
    {
      label: '直连商户',
      value: String(total.value),
      unit: '户',
      hint: '按当前筛选条件由服务端统计'
    },
    { label: '本页已开通', value: String(active), unit: '户', tone: active > 0 ? 'up' : 'neutral' },
    { label: '本页待签约', value: String(pending), unit: '户', tone: pending > 0 ? 'warn' : 'neutral' },
    { label: '本页停用/注销', value: String(stopped), unit: '户' }
  ]
})

const columns = computed<readonly PayTableColumn[]>(() => {
  const base: PayTableColumn[] = [
    { key: 'mch_no', title: '直连商户号', dataIndex: 'mch_no', width: 170 },
    { key: 'mch_name', title: '名称', dataIndex: 'mch_name', width: 180 },
    { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 120 },
    { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
    { key: 'settle_mode', title: '结算模式', dataIndex: 'settle_mode', width: 110 },
    { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 100 },
    { key: 'combine_pay_enabled', title: '合单', dataIndex: 'combine_pay_enabled', width: 80 }
  ]
  return canAnyAction.value
    ? [...base, { key: 'actions', title: '操作', dataIndex: 'actions', width: 200 }]
    : base
})

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '直连商户号', value: value.mch_no },
    { label: '商户名称', value: value.mch_name },
    { label: '租户', value: value.tenant_id },
    { label: '状态', value: statusLabel('merchant', value.status) },
    { label: '结算模式', value: statusLabel('settleMode', value.settle_mode as string | null) },
    { label: '渠道', value: value.channel_code || '—' },
    { label: '合单', value: value.combine_pay_enabled === 1 ? '已开启' : '未开启' }
  ]
})

function queryParams(): Record<string, string | undefined> {
  return { status: filters.status || undefined, keyword: filters.keyword || undefined }
}

function onSearch(): void {
  void search(queryParams())
}

function onReset(): void {
  filters.status = ''
  filters.keyword = ''
  void reset()
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

/** 表格 `record` 是 `Record<string, unknown>`；台账型 prop 需要收窄成视图模型。 */
/** 打开渠道配置弹窗。只传必要字段，不把整行 record 塞进 props。 */
function openChannelConfig(record: Record<string, unknown>): void {
  configTarget.value = {
    mch_no: String(record['mch_no'] ?? ''),
    mch_name: String(record['mch_name'] ?? ''),
    channel_code: String(record['channel_code'] ?? '')
  }
}

function asTarget(record: Record<string, unknown>): DirectMchView {
  return {
    tenant_id: String(record['tenant_id'] ?? ''),
    mch_no: String(record['mch_no'] ?? ''),
    mch_name: String(record['mch_name'] ?? ''),
    status: String(record['status'] ?? ''),
    settle_mode: String(record['settle_mode'] ?? ''),
    channel_code: String(record['channel_code'] ?? ''),
    combine_pay_enabled: Number(record['combine_pay_enabled'] ?? 0)
  }
}

async function openDetail(record: Record<string, unknown>): Promise<void> {
  const target = asTarget(record)
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchAdminDirectDetail(target.tenant_id, target.mch_no)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

/** 子组件只回传"发生了什么"；结论一律用服务端 note，页面不自造"成功"文案。 */
function onChanged(note: string): void {
  notice.value = note
  editTarget.value = null
  terminateTarget.value = null
  void load()
}

function onCreated(mchNo: string): void {
  notice.value = `已建档：${mchNo}（状态以服务端返回为准，通常为 PENDING_SIGN）。建档完成不等于已开通，可关闭本抽屉。`
  wizardOpen.value = false
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">直连商户</h1>
        <p class="page__hint">
          直连独立数据域：归属标识固定 0、服务商视图不可见。本端提供<strong
            >建档 → 编辑 → 停用 / 注销</strong
          >；建档结果由服务端返回，完成建档不等于已开通。
        </p>
      </div>
      <div class="page__header-actions">
        <button v-if="canCreate" type="button" class="button" @click="wizardOpen = true">
          建档
        </button>
        <ExportButton
          path="/v1/admin/dm/export"
          permission="merchant.direct.export"
          export-type="直连商户"
          label="导出"
          :query="queryParams()"
        />
      </div>
    </header>

    <PayStatStrip :items="stats" label="直连商户概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>关键字</span>
        <input v-model="filters.keyword" placeholder="商户号/名称" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="PENDING_SIGN">待签约</option>
          <option value="SIGNED">已签约</option>
          <option value="ACTIVE">已开通</option>
          <option value="SUSPENDED">已停用</option>
          <option value="CLEARED">已注销</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <PayDetailPanel
      v-if="detail"
      title="直连商户详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <DmMerchantTable
      :columns="columns"
      :rows="rows"
      :total="total"
      :page="page"
      :page-size="pageSize"
      :loading="listStatus === 'loading'"
      :state="tableState"
      :error-text="errorMessage"
      :can-detail="canDetail"
      :can-update="canUpdate"
      :can-channel-config="canChannelConfig"
      :can-terminate="canTerminate"
      @retry="load"
      @page-change="setPage"
      @detail="openDetail"
      @edit="editTarget = asTarget($event)"
      @terminate="terminateTarget = asTarget($event)"
      @channel-config="openChannelConfig($event)"
    />

    <DmCreateWizard
      :open="wizardOpen"
      :can-create="canCreate"
      @close="wizardOpen = false"
      @created="onCreated"
    />

    <DmEditPanel
      :open="editTarget !== null"
      :mch-no="editTarget?.mch_no ?? ''"
      :mch-name="editTarget?.mch_name ?? ''"
      :can-update="canUpdate"
      @close="editTarget = null"
      @saved="onChanged"
    />

    <DmDeactivatePanel
      :open="terminateTarget !== null"
      :mch-no="terminateTarget?.mch_no ?? ''"
      :tenant-id="terminateTarget?.tenant_id ?? ''"
      :mch-name="terminateTarget?.mch_name ?? ''"
      :status="terminateTarget?.status ?? ''"
      :can-deactivate="canDeactivate"
      :can-close="canClose"
      @close="terminateTarget = null"
      @changed="onChanged"
    />

    <DmChannelConfigPanel
      :open="configTarget !== null"
      :mch-no="configTarget?.mch_no ?? ''"
      :mch-name="configTarget?.mch_name ?? ''"
      :channel-code="configTarget?.channel_code ?? ''"
      :can-read-secret="canReadSecret"
      :can-write="canWriteSecret"
      @close="configTarget = null"
      @saved="onChanged"
    />
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-4);
}

.page__header-actions {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}

/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
