<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import {
  PayDataTable,
  PayRing,
  PayStatStrip,
  type PayRingSegment,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  fetchChannelCapabilities,
  saveChannelCapability,
  type ChannelCapability,
  type ChannelView
} from '@/api/channel'
import { session } from '@/stores/instance'
import ChannelPicker from './ChannelPicker.vue'

/** 渠道能力矩阵：一个场景一条记录，支持/不支持决定号源能否开通该场景。 */
const props = defineProps<{ channels: readonly ChannelView[] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('channel.capability.read')
const canWrite = auth.can('channel.capability.write') && !readonly

const SCENE_LABELS: Readonly<Record<string, string>> = {
  B_SCAN: '付款码当面付（被扫）',
  C_SCAN: '扫商户码（主扫）',
  MINI_PROGRAM: '小程序内付款',
  OFFICIAL_ACCOUNT: '公众号内支付',
  H5: '手机浏览器付款',
  APP: '商户 App 内付款',
  PC: '电脑网页扫码',
  FACE: '刷脸 / 刷掌',
  DIGITAL_CNY: '数字人民币'
}

const selected = ref('')
const rows = ref<readonly ChannelCapability[]>([])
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

const nameOf = (code: string): string => SCENE_LABELS[code] ?? code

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
    errorMessage.value = '请填写场景编码'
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
    notify.value = `已保存 ${draft.scene_code} 的能力配置`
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

      <PayDataTable
        :columns="columns"
        :rows="rows"
        row-key="scene_code"
        :loading="loading"
        :error-text="errorMessage"
        empty-text="该渠道还没有能力记录，先新增一条"
        empty-art
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'scene_code'" class="scene">
            <strong>{{ nameOf(String(record.scene_code ?? '')) }}</strong>
            <small>{{ record.scene_code }}</small>
          </span>
          <span v-else-if="column.key === 'supported'">
            {{ Number(record.supported) === 1 ? '支持' : '不支持' }}
          </span>
          <span v-else-if="column.key === 'effective_from'">
            {{ formatDateTime(record.effective_from as string | null) }}
          </span>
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
        <span>场景编码</span>
        <input v-model="draft.scene_code" placeholder="如 B_SCAN" />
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
