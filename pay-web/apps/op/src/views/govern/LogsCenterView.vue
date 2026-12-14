<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayPageState, PayStatStrip, PayTabs, type PayStatItem, type PayTabItem } from '@pos-web/ui'
import {
  LOG_TYPE_META,
  fetchLogs,
  toBackendDateTime,
  verifyLogChain,
  type ChainVerifyResult,
  type LogCategory,
  type LogRow
} from '@/api/log'
import { session } from '@/stores/instance'
import LogFilterBar from './logs/LogFilterBar.vue'
import LogTablePanel from './logs/LogTablePanel.vue'

/**
 * OP-K2 日志中心（需求 §15.6，AUD-16，P-OP-24）。
 *
 * 八类日志用页签而不是八张页面：检索条件完全相同（§15.6.2"各分类共用，不各造一套"），
 * 拆成 8 份表单只会让"我只想搜这个 trace_id"要点 8 次。
 * 后端把类别做成路径参数 `/v1/admin/logs/{category}`，页签切换即换 URL。
 */
const auth = session().auth
const readonly = auth.readonly === true

const visibleTypes = computed(() => LOG_TYPE_META.filter((meta) => auth.can(meta.permission)))
const activeType = ref<LogCategory>(visibleTypes.value[0]?.code ?? 'OP')
const tabItems = computed<readonly PayTabItem[]>(() =>
  visibleTypes.value.map((meta) => ({ key: meta.code, label: meta.label }))
)

/** `datetime-local` 只到分钟；后端 LocalDateTime 可解析该精度。 */
const minuteInput = (date: Date): string => toBackendDateTime(date).slice(0, 16)

const filters = reactive({
  keyword: '',
  businessNo: '',
  traceId: '',
  module: '',
  action: '',
  result: '',
  merchantNo: '',
  operator: '',
  clientIp: '',
  from: minuteInput(new Date(Date.now() - 7 * 86_400_000)),
  to: minuteInput(new Date()),
  size: 20
})
const rows = ref<readonly LogRow[]>([])
const total = ref(0)
const loading = ref(false)
const errorMessage = ref('')
const notice = ref('')
const chain = ref<ChainVerifyResult | null>(null)
const chainBusy = ref(false)

/** 后端链校验要求平台审计岗（requirePlatformAudit）且 tenant_id 必填。 */
const verifyTenantId = computed(() => auth.identity?.tenantId ?? '')
const canVerifyChain = computed(() => auth.dataScope === 'PLATFORM' && !!verifyTenantId.value)

const stats = computed<readonly PayStatItem[]>(() => {
  const traced = rows.value.filter((row) => !!row.trace_id).length
  return [
    { label: '当前页条数', value: String(rows.value.length), unit: '条', hint: '每页最多 200 条' },
    {
      label: '命中总数',
      value: String(total.value),
      unit: '条',
      hint: '单次查询上限 31 天，超范围请走导出'
    },
    {
      label: '可追链路',
      value: String(traced),
      unit: '条',
      tone: traced > 0 ? 'up' : 'neutral',
      hint: '带 trace_id 的日志可在详情里展开链路'
    },
    {
      label: '哈希链',
      value: chain.value ? (chain.value.intact ? '完好' : '断链') : '未校验',
      tone: chain.value ? (chain.value.intact ? 'up' : 'down') : 'neutral',
      hint: chain.value
        ? `已校验 ${chain.value.checked_count} 条`
        : '只增不改不删；定期校验前一条哈希 + 本条内容'
    }
  ]
})

/** 错误文案统一走 shared，避免与其它页面口径不一致。 */
const errorOf = describeRequestError

async function load(): Promise<void> {
  loading.value = true
  errorMessage.value = ''
  try {
    const page = await fetchLogs({
      category: activeType.value,
      keyword: filters.keyword || undefined,
      business_no: filters.businessNo || undefined,
      trace_id: filters.traceId || undefined,
      module: filters.module || undefined,
      action: filters.action || undefined,
      result: filters.result || undefined,
      merchant_no: filters.merchantNo || undefined,
      operator: filters.operator || undefined,
      client_ip: filters.clientIp || undefined,
      from: filters.from || undefined,
      to: filters.to || undefined,
      page: 1,
      size: filters.size
    })
    rows.value = page.list
    total.value = page.total
  } catch (caught) {
    rows.value = []
    total.value = 0
    errorMessage.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

async function runChainVerify(): Promise<void> {
  chainBusy.value = true
  notice.value = ''
  try {
    chain.value = await verifyLogChain(verifyTenantId.value)
    notice.value = chain.value.intact
      ? `租户 ${chain.value.tenant_id}：${chain.value.message}，已校验 ${chain.value.checked_count} 条。`
      : `租户 ${chain.value.tenant_id}：${chain.value.message}（首个断点 log_no=${chain.value.broken_at_log_no}）。` +
        '可能被直接改库，请立即封存并联系安全岗。'
  } catch (caught) {
    notice.value = errorOf(caught)
  } finally {
    chainBusy.value = false
  }
}

/** 导出：走统一导出中心契约（§15.6.4「导出走 §3.12.3 统一契约」）。 */
const exportBusy = ref(false)
async function onExport(): Promise<void> {
  exportBusy.value = true
  notice.value = ''
  try {
    const { formatRequestIdHint } = await import('@pos-web/ui')
    // 日志导出不自己拼 CSV：统一走导出中心，才有 5000 行阈值、7 天有效、
    // 文件哈希、下载次数与水印这五项（§3.12.3）。
    const { http } = await import('@/api/instance')
    const result = await http.post<{ export_no: string; status: string }>(
      '/v1/admin/export/logs',
      {
        category: activeType.value,
        keyword: filters.keyword || null,
        business_no: filters.businessNo || null,
        trace_id: filters.traceId || null,
        module: filters.module || null,
        action: filters.action || null,
        result: filters.result || null,
        merchant_no: filters.merchantNo || null,
        operator: filters.operator || null,
        client_ip: filters.clientIp || null,
        from: filters.from || null,
        to: filters.to || null,
        purpose: '审计排查'
      },
      { idempotencyKey: createIdempotencyKey() }
    )
    notice.value =
      `已提交导出任务 ${result.export_no}（${result.status === 'RUNNING' ? '排队中' : result.status}）。` +
      '超过 5000 行会异步生成；文件 7 天内有效，下载次数与操作人都会记入导出审计。' +
      `如需排查失败原因，${formatRequestIdHint(undefined).replace('未获取到（网络层失败）', '见导出任务详情')}。`
  } catch (caught) {
    notice.value = errorOf(caught)
  } finally {
    exportBusy.value = false
  }
}

function onReset(): void {
  filters.keyword = ''
  filters.businessNo = ''
  filters.traceId = ''
  filters.module = ''
  filters.action = ''
  filters.result = ''
  filters.merchantNo = ''
  filters.operator = ''
  filters.clientIp = ''
  filters.from = minuteInput(new Date(Date.now() - 7 * 86_400_000))
  filters.to = minuteInput(new Date())
  filters.size = 20
  void load()
}

watch(activeType, () => {
  void load()
})

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="logs__header">
      <div>
        <h1 class="page__title">日志中心</h1>
        <p class="page__hint">
          日志按类别共用一套检索条件；一次查询最多
          <strong>31 天</strong>，默认最近 7 天。操作日志只增不改不删，写库带哈希链；
          资金类日志（渠道交互/回调/查单/任务/资金操作）按业务单号与 traceId 可追全链路。
        </p>
      </div>
    </header>

    <PayPageState
      v-if="visibleTypes.length === 0"
      state="forbidden"
      title="没有访问日志中心的权限"
      description="当前账号缺少「审计日志检索」权限。日志含跨租户数据，仅平台审计与安全岗可查；如需排查，请提交工单由审计岗代为检索。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="日志概览" />

      <PayTabs
        v-if="visibleTypes.length > 1"
        v-model="activeType"
        :items="tabItems"
        label="日志分类"
      />

      <p class="logs__meta">
        保留策略：{{ LOG_TYPE_META.find((meta) => meta.code === activeType)?.retention }}；
        可见范围：{{ LOG_TYPE_META.find((meta) => meta.code === activeType)?.scope }}。
        商户与服务商停用、欠费停机期间，日志<strong>仍可查</strong>——这是申诉与审计的前提。
      </p>

      <LogFilterBar
        v-model:keyword="filters.keyword"
        v-model:business-no="filters.businessNo"
        v-model:trace-id="filters.traceId"
        v-model:module="filters.module"
        v-model:action="filters.action"
        v-model:result="filters.result"
        v-model:merchant-no="filters.merchantNo"
        v-model:operator="filters.operator"
        v-model:client-ip="filters.clientIp"
        v-model:from="filters.from"
        v-model:to="filters.to"
        v-model:size="filters.size"
        :loading="loading"
        :chain-busy="chainBusy"
        :export-busy="exportBusy"
        :can-verify-chain="canVerifyChain"
        can-export
        @search="load"
        @reset="onReset"
        @verify-chain="runChainVerify"
        @export="onExport"
      />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
      <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
      <p v-else-if="!loading && rows.length === 0" class="page__info">
        当前条件下没有匹配日志。资金类类别（渠道交互/回调/查单/资金操作）需先产生对应业务动作；
        查不到不代表"没有发生"，可换 traceId 或放宽时间范围重试。
      </p>

      <LogTablePanel
        :rows="rows"
        :total="total"
        :loading="loading"
        :error-message="errorMessage"
        :readonly="readonly"
        :category="activeType"
        @retry="load"
      />
    </template>
  </section>
</template>

<style scoped>
.logs__header {
  margin-bottom: var(--space-4);
}

.logs__header strong {
  color: var(--ink-2);
  font-weight: 600;
}

.logs__meta {
  margin: var(--space-3) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}

.logs__meta strong {
  color: var(--ink-2);
  font-weight: 600;
}
</style>
