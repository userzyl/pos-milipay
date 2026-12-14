<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, formatDateTime, formatMoney } from '@pos-web/shared'
import {
  PayDataTable,
  PayDetailPanel,
  PayStatusTag,
  type PayDetailItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  changeRouteRuleStatus,
  fetchRouteRuleDetail,
  saveRouteRule,
  type RouteRule,
  type RouteRulePayload
} from '@/api/route'
import { session } from '@/stores/instance'
import RouteRuleForm from './RouteRuleForm.vue'

/** 路由规则列表：详情、编辑、启停。 */
const props = defineProps<{ rows: readonly RouteRule[]; loading: boolean; errorMessage: string }>()
const emit = defineEmits<{ refresh: []; notify: [message: string] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('route.rule.read')
const canDetail = auth.can('route.rule.detail')
const canWrite = auth.can('route.rule.write') && !readonly
const canStatus = auth.can('route.rule.status') && !readonly

const detail = ref<RouteRule | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const showForm = ref(false)
const editing = ref<RouteRule | null>(null)
const saving = ref(false)
const draftStatus = reactive<Record<string, string>>({})

const tableState = computed(() => (canPage ? (props.loading ? 'loading' : 'ready') : 'forbidden'))

const columns: readonly PayTableColumn[] = [
  { key: 'rule_no', title: '规则号', dataIndex: 'rule_no', width: 150 },
  { key: 'rule_name', title: '名称', dataIndex: 'rule_name', width: 160 },
  { key: 'priority', title: '优先级', dataIndex: 'priority', width: 80, align: 'right' },
  { key: 'scene_code', title: '场景', dataIndex: 'scene_code', width: 100 },
  { key: 'amount_range', title: '金额区间', dataIndex: 'amount_min', width: 170, align: 'right' },
  { key: 'version', title: '版本', dataIndex: 'version', width: 80 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 200 }
]

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '规则号', value: value.rule_no },
    { label: '规则名称', value: value.rule_name },
    { label: '优先级', value: String(value.priority) },
    { label: '场景', value: value.scene_code || '—' },
    { label: '类目', value: value.category_code || '—' },
    { label: '区域', value: value.region_code || '—' },
    {
      label: '金额下限',
      value: value.amount_min === null ? '—' : formatMoney({ amountFen: value.amount_min })
    },
    {
      label: '金额上限',
      value: value.amount_max === null ? '—' : formatMoney({ amountFen: value.amount_max })
    },
    { label: '版本', value: value.version || '—' },
    { label: '状态', value: value.status },
    { label: '生效时间', value: formatDateTime(value.effective_from) },
    { label: '目标 JSON', value: value.target_json }
  ]
})

function amountRange(record: Record<string, unknown>): string {
  const min = record.amount_min
  const max = record.amount_max
  const left = min === null || min === undefined ? '不限' : formatMoney({ amountFen: Number(min) })
  const right = max === null || max === undefined ? '不限' : formatMoney({ amountFen: Number(max) })
  return `${left} ~ ${right}`
}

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
    detail.value = await fetchRouteRuleDetail(String(row['rule_no'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  editing.value = props.rows.find((item) => item.rule_no === row['rule_no']) ?? null
  showForm.value = true
}

async function save(payload: RouteRulePayload): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    await saveRouteRule(payload, createIdempotencyKey())
    showForm.value = false
    editing.value = null
    emit('refresh')
    emit('notify', `规则 ${payload.rule_no} 已保存`)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: Record<string, unknown>): Promise<void> {
  const ruleNo = String(row['rule_no'] ?? '')
  const current = String(row['status'] ?? '')
  const target = draftStatus[ruleNo] || (current === 'ENABLED' ? 'DISABLED' : 'ENABLED')
  if (!window.confirm(`确认将规则 ${ruleNo} 变更为 ${target}？`)) return
  actionError.value = ''
  try {
    await changeRouteRuleStatus({ rule_no: ruleNo, status: target }, createIdempotencyKey())
    draftStatus[ruleNo] = ''
    emit('refresh')
    emit('notify', `规则 ${ruleNo} 已变更为 ${target}`)
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}
</script>

<template>
  <div class="pane">
    <div class="pane__actions">
      <button v-if="canWrite" type="button" class="button" @click="openCreate">新建规则</button>
    </div>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <RouteRuleForm
      v-if="showForm"
      :key="editing?.rule_no ?? 'new'"
      :initial="editing"
      :saving="saving"
      @submit="save"
      @cancel="showForm = false"
    />

    <PayDetailPanel
      v-if="detail"
      title="路由规则详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :columns="columns"
      :rows="props.rows"
      row-key="rule_no"
      :state="tableState"
      :loading="props.loading"
      :error-text="props.errorMessage"
      empty-text="暂无路由规则"
      empty-art
      @retry="emit('refresh')"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="routeRule"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'amount_range'">{{ amountRange(record) }}</span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canWrite" type="button" class="link-button" @click="openEdit(record)">
          编辑
        </button>
        <button v-if="canStatus" type="button" class="link-button" @click="toggle(record)">
          {{ String(record.status) === 'ENABLED' ? '停用' : '启用' }}
        </button>
      </template>
    </PayDataTable>
  </div>
</template>
