<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, resolveStatus } from '@pos-web/shared'
import {
  PayDataTable,
  PayDrawer,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  PayTabs,
  type PayStatItem,
  type PayTableColumn,
  type PayTabItem
} from '@pos-web/ui'
import {
  batchNotifySourceOwners,
  batchRemoveSourceRoute,
  changeAdminSourceStatus,
  fetchAdminSourceDetail,
  fetchAdminSources,
  fetchSourceAppids,
  fetchSourceCapacity,
  fetchSourceCostVersions,
  fetchSourceHealth,
  fetchSourceParam,
  fetchSourceScenes,
  saveSourceAppid,
  saveSourceCapacity,
  saveSourceParam,
  saveSourceScene,
  type SourceAppidView,
  type SourceBatchResult,
  type SourceCapacityView,
  type SourceCostVersionView,
  type SourceHealthView,
  type SourceParamView,
  type SourceSceneView,
  type SourceView
} from '@/api/source'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'
import { fetchSourceAdminList, type SourceAdminView } from '@/api/source-edit'
import { fetchChannelAdminList, type ChannelAdminView } from '@/api/channel-edit'
import { fetchServiceProviders, type SpView } from '@/api/sp'
import SourceCreateForm from './edit/SourceCreateForm.vue'
import SourceMigrateForm from './edit/SourceMigrateForm.vue'

/** P-OP-12 号源列表（channel.source.read）+ 详情五页签（08 §2.1）。 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('channel.source.read')
const canStatus = auth.can('channel.account.online') && !readonly

const filters = reactive({
  channel_code: '',
  source_no: '',
  source_name: '',
  sp_no: '',
  status: '',
  scene: '',
  quota_warning: false
})
const {
  rows,
  status: listStatus,
  errorMessage,
  load
} = useList<SourceView>(() => {
  const query: Record<string, string | boolean | undefined> = {
    channel_code: filters.channel_code || undefined,
    source_no: filters.source_no || undefined,
    source_name: filters.source_name || undefined,
    sp_no: filters.sp_no || undefined,
    status: filters.status || undefined,
    scene: filters.scene || undefined,
    quota_warning: filters.quota_warning || undefined
  }
  return fetchAdminSources(query)
})

const detail = ref<SourceView | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const statusDraft = reactive<Record<string, string>>({})

const NEXT_STATUS: Readonly<Record<string, readonly string[]>> = {
  NOT_EFFECTIVE: ['EFFECTIVE', 'SUSPENDED', 'OFFLINE'],
  EFFECTIVE: ['WARNING', 'SUSPENDED', 'OFFLINE'],
  WARNING: ['EFFECTIVE', 'SUSPENDED', 'OFFLINE'],
  SUSPENDED: ['EFFECTIVE', 'OFFLINE'],
  OFFLINE: ['NOT_EFFECTIVE', 'EFFECTIVE']
}

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const listStats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const effective = all.filter((row) => row.status === 'EFFECTIVE').length
  const scored = all.filter((row) => typeof row.health_score === 'number')
  const avg =
    scored.length === 0
      ? null
      : Math.round(scored.reduce((sum, row) => sum + (row.health_score ?? 0), 0) / scored.length)
  return [
    { label: '号源总数', value: String(all.length), unit: '个', hint: '按当前渠道条件统计' },
    { label: '生效中', value: String(effective), unit: '个' },
    {
      label: '平均健康分',
      value: avg === null ? '—' : String(avg),
      tone: avg !== null && avg < 80 ? 'warn' : 'neutral'
    }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'source_no', title: '号源号', dataIndex: 'source_no', width: 170 },
  { key: 'source_name', title: '号源名称', dataIndex: 'source_name', width: 160 },
  { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 100 },
  { key: 'owner_tenant_id', title: '归属租户', dataIndex: 'owner_tenant_id', width: 120 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'remain_quota', title: '剩余额度', dataIndex: 'remain_quota', width: 110, align: 'right' },
  { key: 'health_score', title: '健康分', dataIndex: 'health_score', width: 90, align: 'right' },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 220 }
]

type TabKey = 'capacity' | 'scenes' | 'appids' | 'param' | 'health'

interface TabDef {
  readonly key: TabKey
  readonly label: string
  readonly code: string
}

const TAB_DEFS: readonly TabDef[] = [
  { key: 'capacity', label: '容量与限额', code: 'channel.capacity.read' },
  { key: 'scenes', label: '场景权限', code: 'channel.scene.read' },
  { key: 'appids', label: 'AppID 绑定', code: 'channel.appid.read' },
  { key: 'param', label: '接入参数', code: 'channel.param.read' },
  { key: 'health', label: '健康看板', code: 'channel.health.read' }
]

const tabs = computed<readonly TabDef[]>(() => TAB_DEFS.filter((tab) => auth.can(tab.code)))
const tabItems = computed<readonly PayTabItem[]>(() =>
  tabs.value.map((tab) => ({ key: tab.key, label: tab.label }))
)
const activeTab = ref<TabKey>('capacity')
const tabLoading = ref(false)
const tabError = ref('')

/** 号源建档 / 迁移统一走右侧抽屉（标准 CRUD），不再占用页签。 */
const manageOpen = ref(false)
const manageMode = ref<'create' | 'migrate'>('create')
const manageInitialSourceNo = ref('')
const canCreate = auth.can('channel.source.create') && !readonly
const editSources = ref<readonly SourceAdminView[]>([])
const editChannels = ref<readonly ChannelAdminView[]>([])
const editProviders = ref<readonly SpView[]>([])
const editLoading = ref(false)
const editError = ref('')
const editNotice = ref('')

function openManage(mode: 'create' | 'migrate', sourceNo = ''): void {
  manageMode.value = mode
  manageInitialSourceNo.value = sourceNo
  manageOpen.value = true
  if (editSources.value.length === 0 && !editLoading.value) {
    void loadEditData()
  }
}

function closeManage(): void {
  manageOpen.value = false
}

async function loadEditData(): Promise<void> {
  editLoading.value = true
  editError.value = ''
  try {
    const [sourceRows, channelRows, spPage] = await Promise.all([
      fetchSourceAdminList(),
      fetchChannelAdminList(),
      fetchServiceProviders({ page: 1, page_size: 100 })
    ])
    editSources.value = sourceRows
    editChannels.value = channelRows
    editProviders.value = spPage.list
  } catch (caught) {
    editError.value = caught instanceof Error ? caught.message : '加载失败'
  } finally {
    editLoading.value = false
  }
}

function onEditDone(message: string): void {
  editNotice.value = message
  manageOpen.value = false
  void loadEditData()
  void load()
}

const editBlockedChannels = computed(() =>
  editChannels.value.filter((row) => !row.adapter_ready).map((row) => row.channel_name)
)

const capacity = ref<SourceCapacityView | null>(null)
const costVersions = ref<readonly SourceCostVersionView[]>([])
const scenes = ref<readonly SourceSceneView[]>([])
const appids = ref<readonly SourceAppidView[]>([])
const param = ref<SourceParamView | null>(null)
const healthRows = ref<readonly SourceHealthView[]>([])

const canCapacityWrite = computed(() => auth.can('channel.capacity.write') && !readonly)
const canSceneWrite = computed(() => auth.can('channel.scene.write') && !readonly)
const canAppidWrite = computed(() => auth.can('channel.appid.write') && !readonly)
const canParamWrite = computed(() => auth.can('channel.param.write') && !readonly)
const canCostRead = computed(() => auth.can('channel.cost.read'))

const capacityDraft = reactive({
  single_limit: '',
  daily_limit: '',
  monthly_limit: '',
  tps_limit: '',
  warn_threshold: '',
  temp_limit: '',
  temp_expire_at: ''
})
const paramDraft = reactive({
  sp_mch_no: '',
  key_plain: '',
  cert_plain: '',
  cert_expire_at: '',
  notify_url: '',
  timeout_ms: '',
  retry_times: '',
  param_version: ''
})
const appidDraft = reactive({ sp_appid: '', sub_appid: '' })
const sceneDraft = reactive({ scene_code: '', receipt_no: '' })
const editing = reactive({ capacity: false, param: false })
const saving = ref(false)

function percentOf(used: number | null | undefined, limit: number | null | undefined): number {
  if (!used || !limit || limit <= 0) return 0
  return Math.min(100, Math.round((used / limit) * 100))
}

const dailyPercent = computed(() =>
  percentOf(capacity.value?.used_today, capacity.value?.daily_limit)
)
const monthlyPercent = computed(() =>
  percentOf(capacity.value?.used_month, capacity.value?.monthly_limit)
)

const capacityStats = computed<readonly PayStatItem[]>(() => {
  const value = capacity.value
  if (!value) return []
  const today = value.used_today ?? 0
  const daily = value.daily_limit ?? 0
  const month = value.used_month ?? 0
  const monthly = value.monthly_limit ?? 0
  return [
    {
      label: '今日已用 / 日限额',
      value: `${today}`,
      unit: daily > 0 ? `/ ${daily}` : '',
      hint: daily > 0 ? '超过预警阈值会在此提示' : '未配置日限额'
    },
    {
      label: '本月已用 / 月限额',
      value: `${month}`,
      unit: monthly > 0 ? `/ ${month}` : '',
      hint: monthly > 0 ? '' : '未配置月限额'
    },
    {
      label: 'TPS 上限',
      value: value.tps_limit === null ? '—' : String(value.tps_limit),
      unit: '笔/秒'
    },
    {
      label: '预警阈值',
      value: value.warn_threshold === null ? '—' : String(value.warn_threshold),
      unit: '%'
    }
  ]
})

const latestHealth = computed<SourceHealthView | null>(() => healthRows.value[0] ?? null)
const healthStats = computed<readonly PayStatItem[]>(() => {
  const value = latestHealth.value
  if (!value) return []
  const rate = value.success_rate === null ? null : Math.round(value.success_rate * 1000) / 10
  const unknown = value.unknown_ratio === null ? null : Math.round(value.unknown_ratio * 1000) / 10
  return [
    {
      label: '成功率',
      value: rate === null ? '—' : String(rate),
      unit: '%',
      tone: rate !== null && rate < 95 ? 'down' : 'up',
      hint: `统计日 ${value.stat_date || '—'}`
    },
    {
      label: '未知态占比',
      value: unknown === null ? '—' : String(unknown),
      unit: '%',
      tone: unknown !== null && unknown > 1 ? 'warn' : 'neutral',
      hint: '未知态会掩盖真实失败，必须与成功率同看'
    },
    {
      label: '平均耗时',
      value: value.avg_cost_ms === null ? '—' : String(value.avg_cost_ms),
      unit: 'ms'
    },
    {
      label: '样本数',
      value: value.sample_cnt === null ? '—' : String(value.sample_cnt),
      unit: '笔'
    }
  ]
})

const failTop5 = computed<readonly string[]>(() => {
  const raw = latestHealth.value?.fail_top5_json
  if (!raw) return []
  try {
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return parsed.slice(0, 5).map((item: unknown) => {
      if (typeof item === 'string') return item
      if (item && typeof item === 'object') {
        const record = item as Record<string, unknown>
        const label = String(record['code'] ?? record['reason'] ?? record['name'] ?? '')
        const count = record['count'] ?? record['cnt']
        return count === undefined ? label : `${label}（${String(count)} 笔）`
      }
      return String(item)
    })
  } catch {
    return [raw]
  }
})

const sceneColumns: readonly PayTableColumn[] = [
  { key: 'scene_code', title: '场景编码', dataIndex: 'scene_code', width: 140 },
  { key: 'opened', title: '状态', dataIndex: 'opened', width: 90 },
  { key: 'receipt_no', title: '回执号', dataIndex: 'receipt_no', width: 150 },
  { key: 'opened_at', title: '开通时间', dataIndex: 'opened_at', width: 160 },
  { key: 'expire_at', title: '到期', dataIndex: 'expire_at', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 100 }
]

const appidColumns: readonly PayTableColumn[] = [
  { key: 'sp_appid', title: '服务商 AppID', dataIndex: 'sp_appid', width: 170 },
  { key: 'sub_appid', title: '子 AppID', dataIndex: 'sub_appid', width: 170 },
  { key: 'bind_status', title: '绑定状态', dataIndex: 'bind_status', width: 110 },
  { key: 'bound_at', title: '绑定时间', dataIndex: 'bound_at', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 100 }
]

const costColumns: readonly PayTableColumn[] = [
  { key: 'version_no', title: '成本版本', dataIndex: 'version_no', width: 110 },
  { key: 'effective_from', title: '生效时间', dataIndex: 'effective_from', width: 170 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'visible_scope', title: '可见范围', dataIndex: 'visible_scope', width: 110 }
]

function nextStatuses(current: string): readonly string[] {
  return NEXT_STATUS[current] ?? []
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

function fillCapacity(value: SourceCapacityView | null): void {
  capacityDraft.single_limit = value?.single_limit == null ? '' : String(value.single_limit)
  capacityDraft.daily_limit = value?.daily_limit == null ? '' : String(value.daily_limit)
  capacityDraft.monthly_limit = value?.monthly_limit == null ? '' : String(value.monthly_limit)
  capacityDraft.tps_limit = value?.tps_limit == null ? '' : String(value.tps_limit)
  capacityDraft.warn_threshold = value?.warn_threshold == null ? '' : String(value.warn_threshold)
  capacityDraft.temp_limit = value?.temp_limit == null ? '' : String(value.temp_limit)
  capacityDraft.temp_expire_at = value?.temp_expire_at ?? ''
}

function fillParam(value: SourceParamView | null): void {
  paramDraft.sp_mch_no = value?.sp_mch_no ?? ''
  paramDraft.notify_url = value?.notify_url ?? ''
  paramDraft.timeout_ms = value?.timeout_ms == null ? '' : String(value.timeout_ms)
  paramDraft.retry_times = value?.retry_times == null ? '' : String(value.retry_times)
  paramDraft.param_version = value?.param_version ?? ''
  paramDraft.cert_expire_at = value?.cert_expire_at ?? ''
  paramDraft.key_plain = ''
  paramDraft.cert_plain = ''
}

async function loadTab(): Promise<void> {
  const sourceNo = detail.value?.source_no ?? ''
  if (!sourceNo) return
  tabLoading.value = true
  tabError.value = ''
  try {
    if (activeTab.value === 'capacity') {
      const [capacityValue, versions] = await Promise.all([
        fetchSourceCapacity(sourceNo),
        canCostRead.value ? fetchSourceCostVersions(sourceNo).catch(() => []) : Promise.resolve([])
      ])
      capacity.value = capacityValue
      costVersions.value = versions
      fillCapacity(capacityValue)
    } else if (activeTab.value === 'scenes') {
      scenes.value = await fetchSourceScenes(sourceNo)
    } else if (activeTab.value === 'appids') {
      appids.value = await fetchSourceAppids(sourceNo)
    } else if (activeTab.value === 'param') {
      const value = await fetchSourceParam(sourceNo)
      param.value = value
      fillParam(value)
    } else {
      healthRows.value = await fetchSourceHealth(sourceNo)
    }
  } catch (caught) {
    tabError.value = errorOf(caught)
  } finally {
    tabLoading.value = false
  }
}

async function openDetail(row: Record<string, unknown>): Promise<void> {
  const sourceNo = String(row['source_no'] ?? '')
  detail.value = {
    source_no: sourceNo,
    channel_code: String(row['channel_code'] ?? ''),
    source_name: String(row['source_name'] ?? ''),
    owner_tenant_id: String(row['owner_tenant_id'] ?? ''),
    status: String(row['status'] ?? ''),
    remain_quota: (row['remain_quota'] as number | null) ?? null,
    health_score: (row['health_score'] as number | null) ?? null
  }
  activeTab.value = tabs.value[0]?.key ?? 'capacity'
  editing.capacity = false
  editing.param = false
  actionError.value = ''
  detailLoading.value = true
  try {
    detail.value = await fetchAdminSourceDetail(sourceNo)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
  await loadTab()
}

function closeDetail(): void {
  detail.value = null
  capacity.value = null
  scenes.value = []
  appids.value = []
  param.value = null
  healthRows.value = []
  costVersions.value = []
  tabError.value = ''
}

async function submitStatus(row: Record<string, unknown>): Promise<void> {
  const sourceNo = String(row['source_no'] ?? '')
  const target = statusDraft[sourceNo] ?? ''
  if (!target) {
    actionError.value = '请选择目标状态'
    return
  }
  if (!window.confirm(`确认将号源 ${sourceNo} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changeAdminSourceStatus({ source_no: sourceNo, status: target }, createIdempotencyKey())
    statusDraft[sourceNo] = ''
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

/** §4.10.3 批量摘路由：作用于当前筛选结果，逐条展示真实失败。 */
async function batchRouteRemove(): Promise<void> {
  const sourceNos = rows.value.map((row) => row.source_no)
  if (sourceNos.length === 0) return
  if (!window.confirm(`确认对当前 ${sourceNos.length} 个号源批量摘路由？号源不会被停用，只是不再进入路由候选集。`)) {
    return
  }
  actionError.value = ''
  try {
    const results = await batchRemoveSourceRoute(sourceNos, '批量摘路由', createIdempotencyKey())
    const failed = results.filter((item: SourceBatchResult) => !item.success)
    actionError.value =
      failed.length === 0
        ? ''
        : `批量摘路由部分失败：${failed.map((item) => `${item.source_no}（${item.message}）`).join('；')}`
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

/** §4.10.3 批量通知负责人：通知服务不可用时如实展示失败，不显示"已通知"。 */
async function batchNotify(): Promise<void> {
  const sourceNos = rows.value.map((row) => row.source_no)
  if (sourceNos.length === 0) return
  const message = window.prompt('通知负责人的内容', '请关注号源额度/健康状态')
  if (!message) return
  actionError.value = ''
  try {
    const results = await batchNotifySourceOwners(sourceNos, message, createIdempotencyKey())
    const failed = results.filter((item: SourceBatchResult) => !item.success)
    actionError.value =
      failed.length === 0
        ? ''
        : `批量通知部分失败：${failed.map((item) => `${item.source_no}（${item.message}）`).join('；')}`
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

/** §4.3 场景三态：待回执不得显示为已开通。 */
function sceneState(record: Record<string, unknown>): string {
  if (record.apply_status === 'OPENED' || Number(record.opened) === 1) return '已开通'
  if (record.apply_status === 'APPLIED_PENDING_RECEIPT') return '已申请待回执'
  return '未申请'
}

async function saveCapacity(): Promise<void> {
  if (!detail.value) return
  actionError.value = ''
  saving.value = true
  try {
    await saveSourceCapacity(
      {
        source_no: detail.value.source_no,
        single_limit: Number(capacityDraft.single_limit || 0),
        daily_limit: Number(capacityDraft.daily_limit || 0),
        monthly_limit: Number(capacityDraft.monthly_limit || 0),
        tps_limit: Number(capacityDraft.tps_limit || 0),
        warn_threshold: Number(capacityDraft.warn_threshold || 80),
        temp_limit: capacityDraft.temp_limit ? Number(capacityDraft.temp_limit) : null,
        temp_expire_at: capacityDraft.temp_expire_at || null,
        // §4.3：填了临时额度即视为临时提额，立即生效；否则常规变更次日 00:00。
        immediate: Boolean(capacityDraft.temp_limit)
      },
      createIdempotencyKey()
    )
    editing.capacity = false
    await loadTab()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function toggleScene(row: Record<string, unknown>, opened: number): Promise<void> {
  if (!detail.value) return
  const sceneCode = String(row['scene_code'] ?? '')
  if (!window.confirm(`确认${opened === 1 ? '开通' : '停用'}场景 ${sceneCode}？`)) return
  actionError.value = ''
  saving.value = true
  try {
    await saveSourceScene(
      { source_no: detail.value.source_no, scene_code: sceneCode, opened },
      createIdempotencyKey()
    )
    await loadTab()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function addScene(): Promise<void> {
  if (!detail.value || !sceneDraft.scene_code) {
    actionError.value = '请填写场景编码'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await saveSourceScene(
      {
        source_no: detail.value.source_no,
        scene_code: sceneDraft.scene_code,
        opened: 1,
        receipt_no: sceneDraft.receipt_no || undefined
      },
      createIdempotencyKey()
    )
    sceneDraft.scene_code = ''
    sceneDraft.receipt_no = ''
    await loadTab()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function bindAppid(): Promise<void> {
  if (!detail.value || !appidDraft.sp_appid) {
    actionError.value = '请填写服务商 AppID'
    return
  }
  actionError.value = ''
  saving.value = true
  try {
    await saveSourceAppid(
      {
        source_no: detail.value.source_no,
        sp_appid: appidDraft.sp_appid,
        sub_appid: appidDraft.sub_appid || undefined,
        bind_status: 'BOUND'
      },
      createIdempotencyKey()
    )
    appidDraft.sp_appid = ''
    appidDraft.sub_appid = ''
    await loadTab()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function unbindAppid(row: Record<string, unknown>): Promise<void> {
  if (!detail.value) return
  const spAppid = String(row['sp_appid'] ?? '')
  if (!window.confirm(`确认解绑 AppID ${spAppid}？`)) return
  actionError.value = ''
  saving.value = true
  try {
    await saveSourceAppid(
      { source_no: detail.value.source_no, sp_appid: spAppid, bind_status: 'UNBOUND' },
      createIdempotencyKey()
    )
    await loadTab()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function saveParam(): Promise<void> {
  if (!detail.value) return
  actionError.value = ''
  saving.value = true
  try {
    await saveSourceParam(
      {
        source_no: detail.value.source_no,
        sp_mch_no: paramDraft.sp_mch_no,
        key_plain: paramDraft.key_plain || undefined,
        cert_plain: paramDraft.cert_plain || undefined,
        cert_expire_at: paramDraft.cert_expire_at || undefined,
        notify_url: paramDraft.notify_url,
        timeout_ms: Number(paramDraft.timeout_ms || 0),
        retry_times: Number(paramDraft.retry_times || 0),
        param_version: paramDraft.param_version
      },
      createIdempotencyKey()
    )
    editing.param = false
    await loadTab()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

function onSearch(): void {
  void load()
}

function onReset(): void {
  filters.channel_code = ''
  filters.source_no = ''
  filters.source_name = ''
  filters.sp_no = ''
  filters.status = ''
  filters.scene = ''
  filters.quota_warning = false
  void load()
}

watch(activeTab, () => {
  if (detail.value) void loadTab()
})

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">号源列表</h1>
        <p class="page__hint">
          号源详情分五个页签：容量与限额、场景权限、AppID
          绑定、接入参数、健康看板；无权限的页签不显示。
        </p>
      </div>
      <div class="page__actions">
        <ExportButton
          path="/v1/admin/source/export"
          permission="channel.source.export"
          export-type="号源"
          label="导出号源"
          :query="{ channel_code: filters.channel_code || undefined }"
        />
        <button
          v-if="canStatus && rows.length > 0"
          type="button"
          class="button is-ghost"
          @click="batchRouteRemove"
        >
          批量摘路由
        </button>
        <button
          v-if="canStatus && rows.length > 0"
          type="button"
          class="button is-ghost"
          @click="batchNotify"
        >
          批量通知负责人
        </button>
        <button v-if="canCreate" type="button" class="button" @click="openManage('create')">
          新建号源
        </button>
        <button
          v-if="canCreate"
          type="button"
          class="button is-ghost"
          @click="openManage('migrate')"
        >
          迁移换绑
        </button>
      </div>
    </header>

    <PayStatStrip :items="listStats" label="号源概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>渠道编码</span>
        <input v-model="filters.channel_code" placeholder="channel_code" />
      </label>
      <label class="field">
        <span>号源编号（精确）</span>
        <input v-model="filters.source_no" placeholder="source_no" />
      </label>
      <label class="field">
        <span>号源名称（模糊）</span>
        <input v-model="filters.source_name" placeholder="source_name" />
      </label>
      <label class="field">
        <span>服务商号（模糊）</span>
        <input v-model="filters.sp_no" placeholder="sp_no" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部状态</option>
          <option v-for="item in ['NOT_EFFECTIVE', 'EFFECTIVE', 'WARNING', 'SUSPENDED', 'OFFLINE']" :key="item" :value="item">
            {{ resolveStatus('source', item).label }}
          </option>
        </select>
      </label>
      <label class="field">
        <span>场景</span>
        <input v-model="filters.scene" placeholder="如 NATIVE" />
      </label>
      <label class="field">
        <span>额度预警</span>
        <select v-model="filters.quota_warning">
          <option :value="false">全部</option>
          <option :value="true">仅剩余 &lt; 20%</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="source_no"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无号源"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="source"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'remain_quota' || column.key === 'health_score'">
          {{ record[column.key] ?? '—' }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button
          v-if="auth.can('channel.source.detail')"
          type="button"
          class="link-button"
          @click="openDetail(record)"
        >
          详情
        </button>
        <button
          v-if="canCreate && record.status !== 'OFFLINE'"
          type="button"
          class="link-button"
          @click="openManage('migrate', String(record.source_no ?? ''))"
        >
          迁移
        </button>
        <template v-if="canStatus && nextStatuses(String(record.status ?? '')).length > 0">
          <select v-model="statusDraft[String(record.source_no ?? '')]" class="status-select">
            <option value="">目标状态</option>
            <option
              v-for="next in nextStatuses(String(record.status ?? ''))"
              :key="next"
              :value="next"
            >
              {{ resolveStatus('source', next).label }}
            </option>
          </select>
          <button type="button" class="link-button" @click="submitStatus(record)">变更</button>
        </template>
      </template>
    </PayDataTable>

    <PayDrawer
      :open="detail !== null"
      :title="detail?.source_name || '号源详情'"
      :subtitle="
        detail ? `${detail.source_no} · ${detail.channel_code} · ${detail.owner_tenant_id}` : ''
      "
      width="lg"
      @close="closeDetail"
    >
      <template #actions>
        <PayStatusTag v-if="detail" kind="source" :code="detail.status" />
      </template>

      <p v-if="detailLoading" class="drawer-note">加载中</p>
      <p v-if="tabError" class="page__error" role="alert">{{ tabError }}</p>

      <PayTabs v-if="tabs.length > 1" v-model="activeTab" :items="tabItems" label="号源详情页签" />
      <p v-else-if="tabs.length === 0" class="drawer-note">当前账号没有号源详情的读取权限。</p>

    <div v-if="activeTab === 'capacity' && auth.can('channel.capacity.read')" class="pane">
        <PayStatStrip :items="capacityStats" label="容量与限额" />

        <div class="meter">
          <div class="meter__head">
            <span>今日用量</span>
            <span class="tabular">{{ dailyPercent }}%</span>
          </div>
          <div class="meter__track">
            <span
              class="meter__fill"
              :class="{ 'is-warn': dailyPercent >= (capacity?.warn_threshold ?? 80) }"
              :style="{ width: `${dailyPercent}%` }"
            />
          </div>
        </div>
        <div class="meter">
          <div class="meter__head">
            <span>本月用量</span>
            <span class="tabular">{{ monthlyPercent }}%</span>
          </div>
          <div class="meter__track">
            <span class="meter__fill" :style="{ width: `${monthlyPercent}%` }" />
          </div>
        </div>

        <dl class="kv">
          <div>
            <dt>单笔限额</dt>
            <dd>{{ capacity?.single_limit ?? '—' }}</dd>
          </div>
          <div>
            <dt>日限额</dt>
            <dd>{{ capacity?.daily_limit ?? '—' }}</dd>
          </div>
          <div>
            <dt>月限额</dt>
            <dd>{{ capacity?.monthly_limit ?? '—' }}</dd>
          </div>
          <div>
            <dt>临时额度</dt>
            <dd>{{ capacity?.temp_limit ?? '—' }}</dd>
          </div>
          <div>
            <dt>临时额度到期</dt>
            <dd>{{ formatDateTime(capacity?.temp_expire_at) }}</dd>
          </div>
          <div>
            <dt>预警阈值</dt>
            <dd>{{ capacity?.warn_threshold ?? 80 }}%</dd>
          </div>
          <div>
            <dt>生效时间</dt>
            <dd>{{ formatDateTime(capacity?.effective_from) }}</dd>
          </div>
          <div>
            <dt>操作人 / 审批单</dt>
            <dd>{{ capacity?.audit_by || '—' }} / {{ capacity?.audit_no || '—' }}</dd>
          </div>
        </dl>

        <div class="pane__actions">
          <button
            v-if="canCapacityWrite && !editing.capacity"
            type="button"
            class="button"
            @click="editing.capacity = true"
          >
            调整限额
          </button>
          <button
            v-if="editing.capacity"
            type="button"
            class="button"
            :disabled="saving"
            @click="saveCapacity"
          >
            保存限额
          </button>
          <button
            v-if="editing.capacity"
            type="button"
            class="button is-ghost"
            @click="editing.capacity = false"
          >
            取消
          </button>
        </div>

        <div v-if="editing.capacity" class="form-grid">
          <label class="field">
            <span>单笔限额</span>
            <input v-model="capacityDraft.single_limit" inputmode="numeric" />
          </label>
          <label class="field">
            <span>日限额</span>
            <input v-model="capacityDraft.daily_limit" inputmode="numeric" />
          </label>
          <label class="field">
            <span>月限额</span>
            <input v-model="capacityDraft.monthly_limit" inputmode="numeric" />
          </label>
          <label class="field">
            <span>TPS 上限</span>
            <input v-model="capacityDraft.tps_limit" inputmode="numeric" />
          </label>
          <label class="field">
            <span>预警阈值 %</span>
            <input v-model="capacityDraft.warn_threshold" inputmode="numeric" />
          </label>
          <label class="field">
            <span>临时额度</span>
            <input v-model="capacityDraft.temp_limit" inputmode="numeric" />
          </label>
          <label class="field">
            <span>临时额度到期</span>
            <input v-model="capacityDraft.temp_expire_at" placeholder="2026-12-31T23:59:59+08:00" />
          </label>
        </div>

        <template v-if="canCostRead && costVersions.length > 0">
          <h3 class="pane__title">成本版本</h3>
          <PayDataTable
            :columns="costColumns"
            :rows="costVersions"
            row-key="version_no"
            state="empty"
            empty-text="暂无成本版本"
            empty-art
          >
            <template #bodyCell="{ column, record }">
              <span v-if="column.key === 'effective_from'">
                {{ formatDateTime(record.effective_from as string | null) }}
              </span>
              <span v-else>{{ record[column.key] ?? '—' }}</span>
            </template>
          </PayDataTable>
        </template>
      </div>

      <div v-if="activeTab === 'scenes' && auth.can('channel.scene.read')" class="pane">
        <PayDataTable
          :columns="sceneColumns"
          :rows="scenes"
          row-key="scene_code"
          state="empty"
          :loading="tabLoading"
          empty-text="该号源还没有场景权限记录，可在下方新增"
          empty-art
        >
          <template #bodyCell="{ column, record }">
            <span v-if="column.key === 'opened'">
              {{ sceneState(record) }}
            </span>
            <span v-else-if="column.key === 'opened_at' || column.key === 'expire_at'">
              {{ formatDateTime(record[column.key] as string | null) }}
            </span>
            <span v-else>{{ record[column.key] ?? '—' }}</span>
          </template>
          <template #actions="{ record }">
            <button
              v-if="canSceneWrite"
              type="button"
              class="link-button"
              :disabled="saving"
              @click="toggleScene(record, Number(record.opened) === 1 ? 0 : 1)"
            >
              {{ Number(record.opened) === 1 ? '停用' : '开通' }}
            </button>
          </template>
        </PayDataTable>

        <div v-if="canSceneWrite" class="form-grid is-inline">
          <label class="field">
            <span>场景编码</span>
            <input v-model="sceneDraft.scene_code" placeholder="如 FACE_PAY" />
          </label>
          <label class="field">
            <span>回执号</span>
            <input v-model="sceneDraft.receipt_no" placeholder="选填" />
          </label>
          <button type="button" class="button" :disabled="saving" @click="addScene">
            开通场景
          </button>
        </div>
      </div>

      <div v-if="activeTab === 'appids' && auth.can('channel.appid.read')" class="pane">
        <PayDataTable
          :columns="appidColumns"
          :rows="appids"
          row-key="sp_appid"
          state="empty"
          :loading="tabLoading"
          empty-text="还没有绑定 AppID，可在下方新增绑定"
          empty-art
        >
          <template #bodyCell="{ column, record }">
            <span v-if="column.key === 'bound_at'">
              {{ formatDateTime(record.bound_at as string | null) }}
            </span>
            <span v-else>{{ record[column.key] ?? '—' }}</span>
          </template>
          <template #actions="{ record }">
            <button
              v-if="canAppidWrite"
              type="button"
              class="link-button"
              :disabled="saving"
              @click="unbindAppid(record)"
            >
              解绑
            </button>
          </template>
        </PayDataTable>

        <div v-if="canAppidWrite" class="form-grid is-inline">
          <label class="field">
            <span>服务商 AppID</span>
            <input v-model="appidDraft.sp_appid" />
          </label>
          <label class="field">
            <span>子 AppID</span>
            <input v-model="appidDraft.sub_appid" placeholder="选填" />
          </label>
          <button type="button" class="button" :disabled="saving" @click="bindAppid">绑定</button>
        </div>
      </div>

      <div v-if="activeTab === 'param' && auth.can('channel.param.read')" class="pane">
        <dl class="kv">
          <div>
            <dt>服务商商户号</dt>
            <dd>{{ param?.sp_mch_no ?? '—' }}</dd>
          </div>
          <div>
            <dt>密钥</dt>
            <dd>{{ param?.key_tail ? `****${param.key_tail}` : '未配置' }}</dd>
          </div>
          <div>
            <dt>证书到期</dt>
            <dd>{{ formatDateTime(param?.cert_expire_at) }}</dd>
          </div>
          <div>
            <dt>回调地址</dt>
            <dd class="is-wrap">{{ param?.notify_url ?? '—' }}</dd>
          </div>
          <div>
            <dt>超时</dt>
            <dd>{{ param?.timeout_ms ?? '—' }} ms</dd>
          </div>
          <div>
            <dt>重试</dt>
            <dd>{{ param?.retry_times ?? '—' }} 次</dd>
          </div>
          <div>
            <dt>参数版本</dt>
            <dd>{{ param?.param_version ?? '—' }}</dd>
          </div>
        </dl>

        <div class="pane__actions">
          <button
            v-if="canParamWrite && !editing.param"
            type="button"
            class="button"
            @click="editing.param = true"
          >
            修改接入参数
          </button>
          <button
            v-if="editing.param"
            type="button"
            class="button"
            :disabled="saving"
            @click="saveParam"
          >
            保存参数
          </button>
          <button
            v-if="editing.param"
            type="button"
            class="button is-ghost"
            @click="editing.param = false"
          >
            取消
          </button>
        </div>

        <div v-if="editing.param" class="form-grid">
          <label class="field">
            <span>服务商商户号</span>
            <input v-model="paramDraft.sp_mch_no" />
          </label>
          <label class="field">
            <span>新密钥（留空不改）</span>
            <input v-model="paramDraft.key_plain" />
          </label>
          <label class="field">
            <span>新证书（留空不改）</span>
            <input v-model="paramDraft.cert_plain" />
          </label>
          <label class="field">
            <span>证书到期</span>
            <input v-model="paramDraft.cert_expire_at" placeholder="ISO 时间" />
          </label>
          <label class="field">
            <span>回调地址</span>
            <input v-model="paramDraft.notify_url" />
          </label>
          <label class="field">
            <span>超时 ms</span>
            <input v-model="paramDraft.timeout_ms" inputmode="numeric" />
          </label>
          <label class="field">
            <span>重试次数</span>
            <input v-model="paramDraft.retry_times" inputmode="numeric" />
          </label>
          <label class="field">
            <span>参数版本</span>
            <input v-model="paramDraft.param_version" />
          </label>
        </div>
      </div>

      <div v-if="activeTab === 'health' && auth.can('channel.health.read')" class="pane">
        <PayStatStrip :items="healthStats" label="健康看板" />
        <p v-if="latestHealth?.quota_warn === 1" class="page__info">
          额度已触发预警：剩余额度低于阈值，请评估扩容或临时提额。
        </p>
        <h3 class="pane__title">失败 Top5</h3>
        <ul v-if="failTop5.length > 0" class="fail-list">
          <li v-for="item in failTop5" :key="item">{{ item }}</li>
        </ul>
        <p v-else class="drawer-note">统计日内没有失败样本。</p>
        <p class="drawer-note">
          异常池待处置数需在交易异常池查看：本页只呈现渠道侧统计，两者口径不同，不能相互替代。
        </p>
      </div>
    </PayDrawer>

    <PayDrawer
      :open="manageOpen"
      :title="manageMode === 'create' ? '新建号源' : '迁移换绑'"
      subtitle="归属服务商 / 渠道 / 通道商模式创建后不可改；换归属只能走迁移，历史按快照统计。"
      width="lg"
      @close="closeManage"
    >
      <p v-if="editNotice" class="page__info" role="status">{{ editNotice }}</p>
      <PayPageState
        v-if="editLoading"
        state="loading"
        title="加载中"
        description="正在读取号源、渠道与服务商清单，用于建档校验与迁移选择。"
      />
      <PayPageState
        v-else-if="editError"
        state="error"
        title="号源建档数据加载失败"
        :description="editError"
        @retry="loadEditData"
      />
      <SourceCreateForm
        v-else-if="manageMode === 'create'"
        :channels="editChannels"
        :providers="editProviders"
        :blocked-channels="editBlockedChannels"
        :readonly="readonly"
        @done="onEditDone"
      />
      <SourceMigrateForm
        v-else
        :sources="editSources"
        :providers="editProviders"
        :initial-source-no="manageInitialSourceNo"
        :readonly="readonly"
        @done="onEditDone"
      />
    </PayDrawer>
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  gap: 16px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}

.page__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: flex-end;
}

.status-select {
  height: 28px;
  padding: 0 6px;
  margin-right: 6px;
  font-family: inherit;
  font-size: 12px;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.drawer-note {
  margin: 10px 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.pane {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 14px;
}

.pane__title {
  margin: 6px 0 0;
  color: var(--ink-2);
  font-weight: 600;
  font-size: var(--text-label);
  letter-spacing: 0.04em;
}

.pane__actions {
  display: flex;
  gap: 8px;
}

.meter {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.meter__head {
  display: flex;
  justify-content: space-between;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.meter__track {
  height: 6px;
  overflow: hidden;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.meter__fill {
  display: block;
  height: 100%;
  background: var(--chart-1);
  border-radius: var(--radius-pill);
  transition: width var(--dur-2) var(--ease-out);
}

.meter__fill.is-warn {
  background: var(--warn);
}

.kv {
  display: grid;
  gap: 0 24px;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  margin: 0;
}

.kv > div {
  display: grid;
  gap: 8px;
  grid-template-columns: 96px minmax(0, 1fr);
  padding: 8px 0;
  border-bottom: 1px solid var(--border);
}

.kv dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.kv dd {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.kv dd.is-wrap {
  word-break: break-all;
}

.form-grid.is-inline {
  align-items: end;
  padding-top: 12px;
  border-top: 1px solid var(--border);
}

.button {
  align-self: end;
  height: 32px;
  padding: 0 14px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: 12px;
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.button.is-ghost {
  color: var(--ink-2);
  background: var(--bg);
  border-color: var(--border-strong);
}

.fail-list {
  padding-left: 18px;
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.8;
}
/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */
@keyframes glass-rise {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.glass-page.page-enter {
  animation: glass-rise var(--dur-base, 420ms) var(--ease-out, cubic-bezier(0.22, 0.61, 0.36, 1))
    both;
}

.glass-page :deep(.pay-stat-strip),
.glass-page :deep(.pay-query-form),
.glass-page :deep(.pay-data-table),
.glass-page :deep(.pay-tabs),
.glass-page :deep(.pay-detail-panel),
.glass-page :deep(.pay-page-state),
.glass-page :deep(.form-grid),
.glass-page :deep(.block),
.glass-page :deep(.card) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

.glass-page .page__title,
.glass-page :deep(.pane__title),
.glass-page :deep(.block__title),
.glass-page :deep(.card__title) {
  background: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  background-clip: text;
  color: transparent;
  -webkit-background-clip: text;
}

.glass-page :deep(.pay-stat-strip__item.is-lead) {
  background: var(--brand-gradient-soft, var(--accent-soft));
}

.glass-page :deep(.pay-data-table__table th) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.1));
  backdrop-filter: blur(10px);
}

.glass-page :deep(.pay-data-table__table td) {
  background: transparent;
}

.glass-page :deep(.pay-data-table__table tbody tr:hover td) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
}

.glass-page :deep(.pay-query-form__submit),
.glass-page :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  border-color: transparent;
}

.glass-page :deep(.pay-query-form__submit:hover:not(:disabled)),
.glass-page
  :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid):hover:not(:disabled)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  box-shadow: 0 8px 22px var(--accent-soft, rgba(58, 49, 184, 0.22));
  filter: brightness(1.06);
}

.glass-page :deep(.pay-stat-strip) {
  transition:
    transform var(--dur-base, 240ms) var(--ease-out, ease),
    box-shadow var(--dur-base, 240ms) var(--ease-out, ease);
}

.glass-page :deep(.pay-stat-strip:hover) {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */
.glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
  animation: glass-rise var(--dur-base, 360ms) var(--ease-out, ease) both;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(1)) {
  animation-delay: 30ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(2)) {
  animation-delay: 60ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(3)) {
  animation-delay: 90ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(4)) {
  animation-delay: 120ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(5)) {
  animation-delay: 150ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(6)) {
  animation-delay: 180ms;
}

@media (width <= 720px) {
  .glass-page :deep(.pay-stat-strip) {
    grid-template-columns: 1fr;
  }

  .glass-page :deep(.pay-stat-strip__item + .pay-stat-strip__item)::before {
    display: none;
  }

  .glass-page :deep(.pay-query-form) {
    flex-direction: column;
    align-items: stretch;
  }
}

@media (prefers-reduced-motion: reduce) {
  .glass-page.page-enter,
  .glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
    animation: none;
  }

  .glass-page :deep(.pay-stat-strip) {
    transition: none;
  }
}
/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */
.glass-page :deep(.create),
.glass-page :deep(.form),
.glass-page :deep(.stepbar) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */
.glass-page :deep(.pay-drawer__panel) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
  border-left: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  box-shadow: var(--glass-shadow, 0 24px 60px rgba(15, 23, 42, 0.2));
  backdrop-filter: blur(22px) saturate(1.2);
}

.glass-page :deep(.pay-drawer__scrim) {
  background: var(--scrim, rgba(5, 9, 20, 0.42));
  backdrop-filter: blur(4px);
}

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */
.glass-page :deep(.pay-query-form:focus-within) {
  border-color: var(--glass-border, rgba(255, 255, 255, 0.28));
  box-shadow:
    var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14)),
    0 0 0 3px var(--accent-soft, rgba(58, 49, 184, 0.18));
}

@media (width <= 720px) {
  .glass-page .page__header {
    flex-direction: column;
  }

  .glass-page .page__actions,
  .glass-page .page__header-actions {
    align-items: flex-start;
    justify-content: flex-start;
    width: 100%;
  }
}

</style>
