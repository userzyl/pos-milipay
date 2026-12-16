<script setup lang="ts">
import { computed, reactive, ref, watch 
} from 'vue'
import { createIdempotencyKey, formatDateTime, displayValue, statusLabel } from '@pos-web/shared'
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
  fetchChannelMaintainWindows,
  saveChannelMaintainWindow,
  type ChannelMaintainWindow,
  type ChannelView
} from '@/api/channel'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'
import ChannelPicker from './ChannelPicker.vue'

/** 维护窗口：窗口内路由应主动绕行，避免把可预见的维护打成交易失败。 */
const props = defineProps<{ channels: readonly ChannelView[] }>()

/**
 * 影响范围的可读化。
 *
 * 原实现直接渲染 `scope_json` 原文 —— 页面上会出现
 * `{"scenes":["NATIVE","JSAPI"]}` 这样的裸 JSON。运营看不出这是
 * "哪些支付场景在维护窗口内受影响"，更没法据此判断要不要通知商户。
 *
 * 这里把 JSON 解成中文短语：场景码走字典，渠道号原样（它是定位键）。
 * 解析失败时退回原文而不是报错 —— 显示原文总好过整列空掉。
 */
function formatScope(raw: unknown): string {
  const text = String(raw ?? '').trim()
  if (!text) return '全渠道'
  try {
    const parsed = JSON.parse(text) as Record<string, unknown>
    const parts: string[] = []
    if (Array.isArray(parsed.scenes) && parsed.scenes.length > 0) {
      parts.push(`场景：${parsed.scenes.map((x) => statusLabel('sceneCode', String(x))).join('、')}`)
    }
    if (Array.isArray(parsed.channels) && parsed.channels.length > 0) {
      parts.push(`渠道：${parsed.channels.join('、')}`)
    }
    if (Array.isArray(parsed.sources) && parsed.sources.length > 0) {
      parts.push(`号源：${parsed.sources.join('、')}`)
    }
    if (parts.length > 0) return parts.join('；')
    // 结构不认识：列出键名，至少让读者知道影响维度
    const keys = Object.keys(parsed)
    return keys.length > 0 ? `按 ${keys.join('、')} 限定` : '全渠道'
  } catch {
    return text
  }
}

const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('channel.maintenance.read')
const canWrite = auth.can('channel.maintenance.write') && !readonly

const selected = ref('')
const rows = ref<readonly ChannelMaintainWindow[]>([])

/**
 * 列表筛选（关键字）。
 *
 * 接口不带筛选参数、全量返回，筛在页面内做 —— 走 `useListFilter`，
 * 13 个列表页共用同一套行为（trim、大小写、空态区分"本来就没有"与"筛没了"）。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } =
  useListFilter<ChannelMaintainWindow>(rows, {
    searchable: (row) => [row.channel_code, row.scope_json, row.reason],
    // 窗口状态走通用启用/停用字典（PLANNED/ACTIVE/DISABLED 都在里面）
    statusOf: (row) => row.status,
    statusOptions: ['PLANNED', 'ACTIVE', 'DISABLED']
  })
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
    if (!selected.value && list.length > 0) {
      // 显式触发：父页面异步取回渠道后赋值，若只依赖 watch(selected) 的副作用，
      // 首次进页面会出现"空表"，手动切换渠道才有数据（实测复现）。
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

            <PayQueryForm @search="() => {}" @reset="clearFilters">


        <label class="field">


          <span>关键字</span>


          <input


            v-model="filters.keyword"


            type="search"


            placeholder="渠道 / 影响范围 / 原因"


            aria-label="按渠道、影响范围或原因搜索"


          />


        </label>


      
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按状态筛选">
            <option value="">全部</option>
            <!--
              维护窗口的新建记录状态恒为 PLANNED（见 fixture 的 maintain-window 保存端点），
              所以这里只给这一个选项 —— 列上"生效中/已停用"这两个永远不会出现的值，
              只会让人以为筛选坏了。
            -->
            <option value="PLANNED">{{ statusLabel('channelStatus', 'PLANNED') }}</option>
          </select>
        </label>
      </PayQueryForm>



      <p v-if="filteredOut" class="page__info">当前没有匹配的记录。可以清空关键字重试。</p>
<PayDataTable
      :searchable="false"
        :columns="columns"
        :rows="visibleRows"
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
          <span v-else-if="column.key === 'scope_json'">{{ formatScope(record.scope_json) }}</span>
          
        <PayStatusTag
          v-else-if="column.key === 'status'"
          kind="channel"
          :code="String(record['status'] ?? '')"
        />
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
      title="维护窗口配置"
      width="lg"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="save">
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
    </PayModal>
  </div>
</template>
