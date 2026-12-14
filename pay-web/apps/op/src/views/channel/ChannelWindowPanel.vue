<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import { PayDataTable, PayStatStrip, type PayStatItem, type PayTableColumn } from '@pos-web/ui'
import {
  fetchChannelMaintainWindows,
  saveChannelMaintainWindow,
  type ChannelMaintainWindow,
  type ChannelView
} from '@/api/channel'
import { session } from '@/stores/instance'
import ChannelPicker from './ChannelPicker.vue'

/** 维护窗口：窗口内路由应主动绕行，避免把可预见的维护打成交易失败。 */
const props = defineProps<{ channels: readonly ChannelView[] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('channel.maintenance.read')
const canWrite = auth.can('channel.maintenance.write') && !readonly

const selected = ref('')
const rows = ref<readonly ChannelMaintainWindow[]>([])
const loading = ref(false)
const errorMessage = ref('')
const notify = ref('')
const saving = ref(false)
const showForm = ref(false)

const draft = reactive({
  window_start: '',
  window_end: '',
  scope_json: '',
  reason: '',
  status: 'PLANNED'
})

const columns: readonly PayTableColumn[] = [
  { key: 'window_start', title: '开始', dataIndex: 'window_start', width: 170 },
  { key: 'window_end', title: '结束', dataIndex: 'window_end', width: 170 },
  { key: 'scope_json', title: '影响范围', dataIndex: 'scope_json', width: 220 },
  { key: 'reason', title: '原因', dataIndex: 'reason', width: 200 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 80 }
]

function toIso(local: string): string | null {
  if (!local) return null
  const parsed = new Date(local)
  return Number.isNaN(parsed.getTime()) ? null : parsed.toISOString()
}

function fromIso(value: string | null): string {
  if (!value) return ''
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return ''
  const pad = (input: number): string => String(input).padStart(2, '0')
  return `${parsed.getFullYear()}-${pad(parsed.getMonth() + 1)}-${pad(parsed.getDate())}T${pad(parsed.getHours())}:${pad(parsed.getMinutes())}`
}

const stats = computed<readonly PayStatItem[]>(() => [
  { label: '窗口数', value: String(rows.value.length), unit: '个' },
  {
    label: '计划中',
    value: String(rows.value.filter((row) => row.status === 'PLANNED').length),
    unit: '个',
    tone: 'warn'
  },
  {
    label: '已结束',
    value: String(rows.value.filter((row) => row.status === 'FINISHED').length),
    unit: '个'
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
    rows.value = await fetchChannelMaintainWindows(selected.value)
  } catch (caught) {
    rows.value = []
    errorMessage.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  draft.window_start = ''
  draft.window_end = ''
  draft.scope_json = ''
  draft.reason = ''
  draft.status = 'PLANNED'
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  draft.window_start = fromIso((row['window_start'] as string | null) ?? null)
  draft.window_end = fromIso((row['window_end'] as string | null) ?? null)
  draft.scope_json = String(row['scope_json'] ?? '')
  draft.reason = String(row['reason'] ?? '')
  draft.status = String(row['status'] ?? 'PLANNED')
  showForm.value = true
}

async function save(): Promise<void> {
  if (!selected.value) return
  const start = toIso(draft.window_start)
  const end = toIso(draft.window_end)
  if (!start || !end) {
    errorMessage.value = '请填写开始与结束时间'
    return
  }
  if (new Date(end).getTime() <= new Date(start).getTime()) {
    errorMessage.value = '结束时间必须晚于开始时间'
    return
  }
  saving.value = true
  errorMessage.value = ''
  notify.value = ''
  try {
    await saveChannelMaintainWindow(
      {
        channel_code: selected.value,
        window_start: start,
        window_end: end,
        scope_json: draft.scope_json || null,
        reason: draft.reason || null,
        status: draft.status
      },
      createIdempotencyKey()
    )
    showForm.value = false
    notify.value = '维护窗口已保存'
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
    if (!selected.value && list.length > 0) selected.value = list[0]?.channel_code ?? ''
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
      hint="窗口内的路由会主动绕行；窗口外恢复正常。"
    />

    <p v-if="!canRead" class="page__info">当前账号没有维护窗口读取权限。</p>
    <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
    <p v-if="notify" class="page__info">{{ notify }}</p>

    <template v-if="canRead && selected">
      <PayStatStrip :items="stats" label="维护窗口概览" />

      <div class="pane__actions">
        <button v-if="canWrite" type="button" class="button" @click="openCreate">新增窗口</button>
      </div>

      <PayDataTable
        :columns="columns"
        :rows="rows"
        row-key="window_start"
        :loading="loading"
        :error-text="errorMessage"
        empty-text="该渠道暂无维护窗口"
        empty-art
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'window_start' || column.key === 'window_end'">
            {{ formatDateTime(record[column.key] as string | null) }}
          </span>
          <span v-else-if="column.key === 'scope_json'">{{ record.scope_json || '全渠道' }}</span>
          <span v-else-if="column.key === 'status'">{{ record.status }}</span>
          <span v-else>{{ record[column.key] ?? '—' }}</span>
        </template>
        <template #actions="{ record }">
          <button v-if="canWrite" type="button" class="link-button" @click="openEdit(record)">
            编辑
          </button>
        </template>
      </PayDataTable>
    </template>

    <form v-if="showForm && canWrite" class="form-grid" @submit.prevent="save">
      <label class="field">
        <span>开始时间</span>
        <input v-model="draft.window_start" type="datetime-local" />
      </label>
      <label class="field">
        <span>结束时间</span>
        <input v-model="draft.window_end" type="datetime-local" />
      </label>
      <label class="field">
        <span>影响范围（JSON）</span>
        <input v-model="draft.scope_json" placeholder='如 {"scene":["B_SCAN"]}；留空为全渠道' />
      </label>
      <label class="field">
        <span>原因</span>
        <input v-model="draft.reason" placeholder="如 渠道侧升级" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="draft.status">
          <option value="PLANNED">计划中</option>
          <option value="ACTIVE">进行中</option>
          <option value="FINISHED">已结束</option>
          <option value="CANCELLED">已取消</option>
        </select>
      </label>
      <div class="form-actions">
        <button type="submit" class="button" :disabled="saving">保存</button>
        <button type="button" class="button is-ghost" @click="showForm = false">取消</button>
      </div>
    </form>
  </div>
</template>
