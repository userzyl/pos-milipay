<script setup lang="ts">
import { computed, reactive, ref, watch 
} from 'vue'
import { createIdempotencyKey, formatDateTime, displayValue, statusLabel, channelScenes, officialSceneOf } from '@pos-web/shared'
import {
  DictText,
  PayDataTable,
  PayRing,
  PayStatStrip,
  type PayRingSegment,
  type PayStatItem,
  type PayTableColumn,
  PayQueryForm,
  PayModal
} from '@pos-web/ui'
import {
  fetchChannelCapabilities,
  saveChannelCapability,
  type ChannelCapability,
  type ChannelView
} from '@/api/channel'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'
import ChannelPicker from './ChannelPicker.vue'

/** 渠道能力矩阵：一个场景一条记录，支持/不支持决定号源能否开通该场景。 */
const props = defineProps<{ channels: readonly ChannelView[] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('channel.capability.read')
const canWrite = auth.can('channel.capability.write') && !readonly

const selected = ref('')
const rows = ref<readonly ChannelCapability[]>([])

/**
 * 列表筛选（关键字）。
 *
 * 接口不带筛选参数、全量返回，筛在页面内做 —— 走 `useListFilter`，
 * 13 个列表页共用同一套行为（trim、大小写、空态区分"本来就没有"与"筛没了"）。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } =
  useListFilter<ChannelCapability>(rows, {
  searchable: (row) => [
    row.scene_code,
    nameOf(row.scene_code),
    officialSceneOf(selected.value, row.scene_code)?.officialName ?? '',
    row.limit_tier,
    row.settle_mode
  ],
  /*
   * 「是否支持」不是枚举码而是 0/1 位。
   * 这里把 0/1 映射成 '1' / '0' 字符串做筛选项 —— 不硬造一个字典
   * （0/1 不是业务码，只是列的是否位）。
   */
  statusOf: (row) => (row.supported === 1 ? '1' : '0'),
  statusOptions: ['1', '0']
})
const loading = ref(false)
const errorMessage = ref('')
const saving = ref(false)
const showForm = ref(false)
const notify = ref('')

const draft = reactive({
  scene_code: '',
  supported: '1',
  limit_tier: '',
  settle_mode: '',
  version: '',
  effective_from: ''
})

const columns: readonly PayTableColumn[] = [
  { key: 'scene_code', title: '支付场景', dataIndex: 'scene_code', width: 220 },
  { key: 'supported', title: '是否支持', dataIndex: 'supported', width: 100 },
  { key: 'limit_tier', title: '限额档', dataIndex: 'limit_tier', width: 120 },
  { key: 'settle_mode', title: '结算模式', dataIndex: 'settle_mode', width: 120 },
  { key: 'version', title: '版本', dataIndex: 'version', width: 90 },
  { key: 'effective_from', title: '生效时间', dataIndex: 'effective_from', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]

/* 统一走 shared 字典：本地 SCENE_LABELS 只覆盖了业务文档那套码，
 * 接口实际返回的是 NATIVE/JSAPI/BARCODE 这套，漏配就会掉回英文。 */
const nameOf = (code: string): string => statusLabel('sceneCode', code)

/** 当前渠道在官方文档里的名称（用于提示文案，如「微信支付」）。 */
const selectedChannelLabel = computed(() => {
  const hit = props.channels.find((item) => item.channel_code === selected.value)
  return hit?.channel_name ?? selected.value
})

/** 该中台标准场景在当前渠道官方文档中的名称；未登记则回退中台场景名。 */
function officialNameOf(code: string): string {
  return officialSceneOf(selected.value, code)?.officialName ?? nameOf(code)
}

/** 新增/覆盖表单的场景选项：渠道官方场景 → 中台标准场景。 */
const formSceneOptions = computed(() => {
  const base = [...channelScenes(selected.value)]
  if (draft.scene_code && !base.some((item) => item.sceneCode === draft.scene_code)) {
    base.push({ sceneCode: draft.scene_code, officialName: officialNameOf(draft.scene_code) })
  }
  return base
})

const supportedCount = computed(() => rows.value.filter((row) => row.supported === 1).length)

const stats = computed<readonly PayStatItem[]>(() => [
  { label: '已配置场景', value: String(rows.value.length), unit: '个' },
  { label: '支持', value: String(supportedCount.value), unit: '个', tone: 'up' },
  {
    label: '不支持',
    value: String(rows.value.length - supportedCount.value),
    unit: '个',
    tone: rows.value.length - supportedCount.value > 0 ? 'warn' : 'neutral'
  }
])

const ringSegments = computed<readonly PayRingSegment[]>(() => {
  if (rows.value.length === 0) return []
  return [
    { label: '支持', value: supportedCount.value, tone: 'up' },
    { label: '不支持', value: rows.value.length - supportedCount.value, tone: 'warn' }
  ]
})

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
    rows.value = await fetchChannelCapabilities(selected.value)
  } catch (caught) {
    rows.value = []
    errorMessage.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  draft.scene_code = ''
  draft.supported = '1'
  draft.limit_tier = ''
  draft.settle_mode = ''
  draft.version = ''
  draft.effective_from = ''
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  draft.scene_code = String(row['scene_code'] ?? '')
  draft.supported = String(row['supported'] ?? 1)
  draft.limit_tier = String(row['limit_tier'] ?? '')
  draft.settle_mode = String(row['settle_mode'] ?? '')
  draft.version = String(row['version'] ?? '')
  draft.effective_from = String(row['effective_from'] ?? '')
  showForm.value = true
}

async function save(): Promise<void> {
  if (!selected.value) return
  if (!draft.scene_code.trim()) {
    errorMessage.value = '请选择支付场景'
    return
  }
  saving.value = true
  errorMessage.value = ''
  notify.value = ''
  try {
    await saveChannelCapability(
      {
        channel_code: selected.value,
        scene_code: draft.scene_code.trim(),
        supported: Number(draft.supported),
        limit_tier: draft.limit_tier || null,
        settle_mode: draft.settle_mode || null,
        version: draft.version || null,
        effective_from: draft.effective_from || null
      },
      createIdempotencyKey()
    )
    showForm.value = false
    notify.value = `已保存 ${selectedChannelLabel.value}「${officialNameOf(draft.scene_code)}」能力（对应中台场景：${nameOf(draft.scene_code)}）`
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
      // 赋值后显式触发一次加载，不要依赖 `watch(selected)` 的副作用。
      // 原因（实测复现）：`props.channels` 由父页面异步取回，赋值发生在 `watch(selected)`
      // 建立之前或同一轮 flush 内，副作用不会执行 → 首次进页面永远空表（KPI 全 0），
      // 手动改选一次渠道才有数据。显式调用让"选中即加载"成为确定的因果，而非时序巧合。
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
      hint="能力是渠道级事实，号源只能在其子集内开通。"
    />

    <p v-if="!canRead" class="page__info">当前账号没有能力矩阵读取权限。</p>
    <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
    <p v-if="notify" class="page__info">{{ notify }}</p>

    <template v-if="canRead && selected">
      <div class="cap-top">
        <div class="cap-stats">
          <PayStatStrip :items="stats" label="能力覆盖" />
        </div>
        <div class="cap-ring">
          <PayRing :segments="ringSegments" label="场景支持占比" unit="个" empty-text="尚未配置" />
        </div>
      </div>

      <div class="pane__actions">
        <button v-if="canWrite" type="button" class="button" @click="openCreate">
          新增 / 覆盖场景
        </button>
      </div>

            <PayQueryForm @search="() => {}" @reset="clearFilters">


        <label class="field">


          <span>关键字</span>


          <input


            v-model="filters.keyword"


            type="search"


            placeholder="场景 / 限额档 / 结算模式"


            aria-label="按场景、限额档或结算模式搜索"


          />


        </label>


      
        <label class="field">
          <span>是否支持</span>
          <select v-model="filters.status" aria-label="按是否支持筛选">
            <option value="">全部</option>
            <option value="1">支持</option>
            <option value="0">不支持</option>
          </select>
        </label>
      </PayQueryForm>



      <p v-if="filteredOut" class="page__info">当前没有匹配的记录。可以清空关键字重试。</p>
<PayDataTable
      :searchable="false"
        :columns="columns"
        :rows="visibleRows"
        row-key="scene_code"
        :loading="loading"
        :error-text="errorMessage"
        empty-text="该渠道还没有能力记录，先新增一条"
        empty-art
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'scene_code'" class="scene">
            <strong>{{ officialNameOf(String(record.scene_code ?? '')) }}</strong>
            <small>对应中台场景：{{ nameOf(String(record.scene_code ?? '')) }}</small>
          </span>
          <span v-else-if="column.key === 'supported'">
            {{ Number(record.supported) === 1 ? '支持' : '不支持' }}
          </span>
          <span v-else-if="column.key === 'effective_from'">
            {{ formatDateTime(record.effective_from as string | null) }}
          </span>
        <DictText
          v-else-if="column.key === 'settle_mode'"
          kind="settleMode"
          :code="record['settle_mode'] as string | null | undefined"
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
      title="渠道能力配置"
      width="lg"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="save">
      <label class="field">
        <span>支付场景（{{ selectedChannelLabel }}官方场景 → 中台标准场景）</span>
        <select v-model="draft.scene_code" aria-label="选择支付场景">
          <option value="">请选择支付场景</option>
          <option v-for="item in formSceneOptions" :key="item.sceneCode" :value="item.sceneCode">
            {{ item.officialName }} → 中台：{{ nameOf(item.sceneCode) }}
          </option>
        </select>
      </label>
      <label class="field">
        <span>是否支持</span>
        <select v-model="draft.supported">
          <option value="1">支持</option>
          <option value="0">不支持</option>
        </select>
      </label>
      <label class="field">
        <span>限额档</span>
        <input v-model="draft.limit_tier" placeholder="如 TIER_1" />
      </label>
      <label class="field">
        <span>结算模式</span>
        <input v-model="draft.settle_mode" placeholder="如 T1 / T0" />
      </label>
      <label class="field">
        <span>版本</span>
        <input v-model="draft.version" placeholder="如 2026-12" />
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

<style scoped>
.cap-top {
  display: flex;
  gap: 18px;
  align-items: center;
  flex-wrap: wrap;
}

.cap-stats {
  flex: 1 1 420px;
  min-width: 0;
}

.cap-ring {
  flex: 0 0 auto;
  padding: 8px 14px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.scene {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.scene small {
  color: var(--ink-3);
  font-size: 11px;
}
</style>
