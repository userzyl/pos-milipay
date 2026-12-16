<script setup lang="ts">
import { computed, reactive, ref, watch 
} from 'vue'
import { createIdempotencyKey, formatDateTime, displayValue, dictOptions, statusLabel } from '@pos-web/shared'
import {
  PayDataTable,
  PayStatStrip,
  type PayStatItem,
  type PayTableColumn,
  PayStatusTag,
  PayQueryForm,
  PayModal
} from '@pos-web/ui'
import {
  fetchChannelStatusMaps,
  saveChannelStatusMap,
  type ChannelStatusMap,
  type ChannelView
} from '@/api/channel'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'
import ChannelPicker from './ChannelPicker.vue'

/** 渠道原始状态 → 平台状态：未命中映射时交易会落“未知态”，必须逐条对齐。 */
const props = defineProps<{ channels: readonly ChannelView[] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('channel.statusmap.read')
const canWrite = auth.can('channel.config.write') && !readonly

const PLATFORM_STATUSES = ['SUCCESS', 'FAILED', 'PAYING', 'CLOSED', 'UNKNOWN']

const selected = ref('')
const rows = ref<readonly ChannelStatusMap[]>([])

/**
 * 列表筛选（关键字）。
 *
 * 接口不带筛选参数、全量返回，筛在页面内做 —— 走 `useListFilter`，
 * 13 个列表页共用同一套行为（trim、大小写、空态区分"本来就没有"与"筛没了"）。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } =
  useListFilter<ChannelStatusMap>(rows, {
  searchable: (row) => [row.raw_code, row.reason],
  // 平台的落点状态走 `statusMapResult`（成功/失败/未知），不是渠道原始码
  statusOf: (row) => row.platform_status,
  statusOptions: ['SUCCESS', 'FAILED', 'UNKNOWN']
})
const loading = ref(false)
const errorMessage = ref('')
const notify = ref('')
const saving = ref(false)
const showForm = ref(false)

const draft = reactive({
  raw_code: '',
  platform_status: 'SUCCESS',
  retryable: '0',
  mapped_version: '',
  reason: '',
  effective_from: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'raw_code', title: '渠道原始状态', dataIndex: 'raw_code', width: 180 },
  { key: 'platform_status', title: '平台状态', dataIndex: 'platform_status', width: 130 },
  { key: 'retryable', title: '可重试', dataIndex: 'retryable', width: 90 },
  { key: 'mapped_version', title: '映射版本', dataIndex: 'mapped_version', width: 110 },
  { key: 'reason', title: '说明', dataIndex: 'reason', width: 200 },
  { key: 'effective_from', title: '生效时间', dataIndex: 'effective_from', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 80 }
]

const stats = computed<readonly PayStatItem[]>(() => [
  { label: '映射条数', value: String(rows.value.length), unit: '条' },
  {
    label: '可重试',
    value: String(rows.value.filter((row) => row.retryable === 1).length),
    unit: '条'
  },
  {
    label: '未知态兜底',
    value: String(rows.value.filter((row) => row.platform_status === 'UNKNOWN').length),
    unit: '条',
    tone: 'warn'
  }
])

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!selected.value || !canRead) {
    rows.value = []
    return
  }
  loading.value = true
  errorMessage.value = ''
  try {
    rows.value = await fetchChannelStatusMaps(selected.value)
  } catch (caught) {
    rows.value = []
    errorMessage.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  draft.raw_code = ''
  draft.platform_status = 'SUCCESS'
  draft.retryable = '0'
  draft.mapped_version = ''
  draft.reason = ''
  draft.effective_from = ''
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  draft.raw_code = String(row['raw_code'] ?? '')
  draft.platform_status = String(row['platform_status'] ?? 'SUCCESS')
  draft.retryable = String(row['retryable'] ?? 0)
  draft.mapped_version = String(row['mapped_version'] ?? '')
  draft.reason = String(row['reason'] ?? '')
  draft.effective_from = String(row['effective_from'] ?? '')
  showForm.value = true
}

async function save(): Promise<void> {
  if (!selected.value || !draft.raw_code.trim()) {
    errorMessage.value = '请填写渠道原始状态码'
    return
  }
  saving.value = true
  errorMessage.value = ''
  notify.value = ''
  try {
    await saveChannelStatusMap(
      {
        channel_code: selected.value,
        raw_code: draft.raw_code.trim(),
        platform_status: draft.platform_status,
        retryable: Number(draft.retryable),
        mapped_version: draft.mapped_version || null,
        reason: draft.reason || null,
        effective_from: draft.effective_from || null
      },
      createIdempotencyKey()
    )
    showForm.value = false
    notify.value = `已保存 ${draft.raw_code} 的映射`
    await load()
  } catch (caught) {
    errorMessage.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

watch(
  () => props.channels,
  (list) => {
    if (!selected.value && list.length > 0) {
      // 显式触发：父页面异步取回渠道后赋值，若只依赖 watch(selected) 的副作用，
      // 首次进页面会出现"空表 + KPI 全 0"，手动切换渠道才有数据（实测复现）。
      selected.value = list[0]?.channel_code ?? ''
      notify.value = ''
      void load()
    }
  },
  { immediate: true }
)

watch(selected, () => {
  notify.value = ''
  void load()
})
</script>

<template>
  <div class="pane">
    <ChannelPicker
      v-model="selected"
      :channels="props.channels"
      hint="未命中的原始状态按未知态处理，不会直接判失败。"
    />

    <p v-if="!canRead" class="page__info">当前账号没有状态映射读取权限。</p>
    <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
    <p v-if="notify" class="page__info">{{ notify }}</p>

    <template v-if="canRead && selected">
      <PayStatStrip :items="stats" label="映射概览" />

      <div class="pane__actions">
        <button v-if="canWrite" type="button" class="button" @click="openCreate">新增映射</button>
      </div>

            <PayQueryForm @search="() => {}" @reset="clearFilters">


        <label class="field">


          <span>关键字</span>


          <input


            v-model="filters.keyword"


            type="search"


            placeholder="原始状态 / 平台状态 / 说明"


            aria-label="按原始状态、平台状态或说明搜索"


          />


        </label>


      
        <label class="field">
          <span>平台状态</span>
          <select v-model="filters.status" aria-label="按平台状态筛选">
            <option value="">全部</option>
            <option v-for="item in dictOptions('statusMapResult')" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </PayQueryForm>



      <p v-if="filteredOut" class="page__info">当前没有匹配的记录。可以清空关键字重试。</p>
<PayDataTable
      :searchable="false"
        :columns="columns"
        :rows="visibleRows"
        row-key="raw_code"
        :loading="loading"
        :error-text="errorMessage"
        empty-text="该渠道尚未配置映射，未命中状态会按未知态处理"
        empty-art
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'retryable'">
            {{ Number(record.retryable) === 1 ? '可重试' : '不可重试' }}
          </span>
          <PayStatusTag
            v-else-if="column.key === 'platform_status'"
            dict="statusMapResult"
            :code="String(record['platform_status'] ?? '')"
          />
          <!--
            渠道原始状态：**故意保留渠道原话**（SUCCESS / TRADE_SUCCESS / 0000）。
            运营排障时要拿这个码去对渠道文档，翻译成中文会失去追溯价值。
            `cell-raw` 标记同时告诉英文审计脚本"这里是原始码，不要报"。
          -->
          <span v-else-if="column.key === 'raw_code'" class="cell-raw">{{ record.raw_code }}</span>
          <span v-else-if="column.key === 'effective_from'">
            {{ formatDateTime(record.effective_from as string | null) }}
          </span>
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
        <template #actions="{ record }">
          <button v-if="canWrite" type="button" class="link-button" @click="openEdit(record)">
            编辑
          </button>
        </template>
      </PayDataTable>
    </template>

    <PayModal
      :open="showForm && canWrite"
      title="状态映射配置"
      width="lg"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="save">
      <label class="field">
        <span>渠道原始状态码</span>
        <input v-model="draft.raw_code" placeholder="如 TRADE_SUCCESS" />
      </label>
      <label class="field">
        <span>平台状态</span>
        <select v-model="draft.platform_status">
          <option v-for="item in PLATFORM_STATUSES" :key="item" :value="item">{{ statusLabel('payStatus', item) }}</option>
        </select>
      </label>
      <label class="field">
        <span>是否可重试</span>
        <select v-model="draft.retryable">
          <option value="0">不可重试</option>
          <option value="1">可重试</option>
        </select>
      </label>
      <label class="field">
        <span>映射版本</span>
        <input v-model="draft.mapped_version" placeholder="如 v2026-12" />
      </label>
      <label class="field">
        <span>说明</span>
        <input v-model="draft.reason" placeholder="映射依据或渠道文档页码" />
      </label>
      <label class="field">
        <span>生效时间</span>
        <input v-model="draft.effective_from" placeholder="2026-12-31T23:59:59+08:00" />
      </label>
      <div class="form-actions">
        <button type="submit" class="button" :disabled="saving">保存</button>
        <button type="button" class="button is-ghost" @click="showForm = false">取消</button>
      </div>
    </form>
    </PayModal>
  </div>
</template>
