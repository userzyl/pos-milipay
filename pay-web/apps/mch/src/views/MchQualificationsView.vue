<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  PAY_EMPTY_SCENE_DEFAULT_LIST,
  PayDataTable,
  PayPageState,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  ANNUAL_CHECK_TEXT,
  QUAL_TYPE_TEXT,
  fetchMchQualifications,
  type MchQualification
} from '@/api/compliance'
import { formatDate } from '@pos-web/shared'
import { session } from '@/stores/instance'

/**
 * P-MC-14 资质台账（需求 §6.12）。
 *
 * 这一页回答的是"我还能不能收款"：类目必备资质一旦过期，新增交易会被限制。
 * 因此排序按剩余天数升序——最紧急的在最上面，而不是按上传时间。
 */
const auth = session().auth
const canRead = auth.can('mch.qualification.read') || auth.can('mch.profile.read')

const rows = ref<readonly MchQualification[]>([])
const loading = ref(false)
const error = ref('')
const filters = reactive({ status: '' })

const columns: readonly PayTableColumn[] = [
  { key: 'qual_name', title: '资质', dataIndex: 'qual_name', width: 160 },
  { key: 'cert_no', title: '证号', dataIndex: 'cert_no', width: 200 },
  { key: 'issuer', title: '发证机关', dataIndex: 'issuer', width: 220 },
  { key: 'valid_to', title: '有效期至', dataIndex: 'valid_to', width: 120 },
  { key: 'days_left', title: '剩余天数', dataIndex: 'days_left', width: 110, align: 'right' },
  { key: 'annual_check', title: '年检', dataIndex: 'annual_check', width: 100 },
  { key: 'version', title: '版本', dataIndex: 'version', width: 70, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 }
]

/** 剩余天数在页面算：它是"今天到有效期"的差值，不是金额，不违反"金额只展示不计算"。 */
function daysLeft(validTo: string): number {
  const end = new Date(`${validTo}T23:59:59+08:00`).getTime()
  if (Number.isNaN(end)) return 0
  return Math.floor((end - Date.now()) / 86_400_000)
}

const sorted = computed(() =>
  [...rows.value].sort((a, b) => daysLeft(a.valid_to) - daysLeft(b.valid_to))
)

const tableRows = computed(() =>
  sorted.value.map((row) => ({ ...row, days_left: daysLeft(row.valid_to) }))
)

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const expiring = all.filter((row) => {
    const left = daysLeft(row.valid_to)
    return left >= 0 && left <= 30
  }).length
  const expired = all.filter((row) => daysLeft(row.valid_to) < 0).length
  return [
    { label: '资质总数', value: String(all.length), unit: '项' },
    {
      label: '30 天内到期',
      value: String(expiring),
      unit: '项',
      tone: expiring > 0 ? ('warn' as const) : ('neutral' as const),
      hint: '到期后限制新增交易'
    },
    { label: '已过期', value: String(expired), unit: '项', tone: expired > 0 ? ('down' as const) : ('neutral' as const) }
  ]
})

const tableState = computed(() => {
  if (!canRead) return 'forbidden' as const
  if (loading.value) return 'loading' as const
  if (error.value) return 'error' as const
  return tableRows.value.length === 0 ? ('empty' as const) : ('ready' as const)
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    rows.value = await fetchMchQualifications({ status: filters.status || undefined })
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

function onReset(): void {
  filters.status = ''
  void load()
}

function qualTypeText(type: string): string {
  return QUAL_TYPE_TEXT[type] ?? type
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">资质台账</h1>
      <p class="page__hint">
        按剩余天数升序排，最紧急的在最上面。类目必备资质过期后会限制新增交易，不是只提示。
      </p>
    </header>

    <PayStatStrip v-if="canRead" :items="stats" label="资质概览" />

    <PayQueryForm :loading="loading" @search="load" @reset="onReset">
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="VALID">有效</option>
          <option value="EXPIRING">即将到期</option>
          <option value="EXPIRED">已过期</option>
        </select>
      </label>
    </PayQueryForm>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="tableRows"
      row-key="qual_no"
      :total="tableRows.length"
      :state="tableState"
      :error-text="error"
      :empty-scene="PAY_EMPTY_SCENE_DEFAULT_LIST"
      empty-text="当前筛选条件下没有资质记录。资质由进件时上传，若尚未进件请先完成进件；若已进件，请检查状态筛选是否为「全部」。"
      @retry="load"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'qual_name'">
          <span class="qual-name">{{ text }}</span>
          <small class="qual-type">{{ qualTypeText(String(record['qual_type'])) }}</small>
        </template>
        <template v-else-if="column.key === 'days_left'">
          <span :class="['days', Number(text) < 0 ? 'is-expired' : Number(text) <= 30 ? 'is-warn' : '']">
            {{ Number(text) < 0 ? `已过期 ${Math.abs(Number(text))} 天` : `${text} 天` }}
          </span>
        </template>
        <template v-else-if="column.key === 'annual_check'">
          {{ ANNUAL_CHECK_TEXT[String(text)] ?? '未核验' }}
        </template>
        <template v-else-if="column.key === 'valid_to'">
          {{ formatDate(String(text)) }}
        </template>
        <template v-else-if="column.key === 'status'">
          <PayStatusTag :code="String(text)" kind="qualification" />
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有查看资质台账的权限，所以这里不显示任何资质。这不是没有资质，请联系商户管理员开通「资质查看」权限。"
    />
  </section>
</template>

<style scoped>
.qual-name {
  display: block;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.qual-type {
  color: var(--ink-3);
  font-size: 11px;
}

.days {
  font-family: var(--font-mono);
  font-variant-numeric: tabular-nums;
}

.days.is-warn {
  color: var(--warn);
}

.days.is-expired {
  color: var(--down);
  font-weight: 600;
}
</style>
