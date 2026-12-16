<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {
  PayDataTable,
  PayStatStrip,
  PayTimeline,
  type PayStatItem,
  type PayTableColumn,
  type PayTimelineEvent,
  PayStatusTag,
  PayModal
} from '@pos-web/ui'
import { degradeRoute, fetchRouteDegrades, recoverRoute, type RouteDegrade } from '@/api/route'
import { session } from '@/stores/instance'

/** 降级开关：`recovered_at` 为空即仍在降级中；恢复必须写原因。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('route.degrade.read')
const canDegrade = auth.can('route.degrade.write') && !readonly
const canRecover = auth.can('route.recover.write') && !readonly

const rows = ref<readonly RouteDegrade[]>([])
const loading = ref(false)
const errorMessage = ref('')
const notify = ref('')
const saving = ref(false)
const showForm = ref(false)
const recoverReason = reactive<Record<number, string>>({})

const draft = reactive({
  switch_code: '',
  scope_type: 'CHANNEL',
  scope_value: '',
  level: 'L2',
  reason: '',
  auto_recover: '0'
})

const columns: readonly PayTableColumn[] = [
  { key: 'switch_code', title: '开关', dataIndex: 'switch_code', width: 150 },
  { key: 'scope', title: '作用范围', dataIndex: 'scope_value', width: 200 },
  { key: 'level', title: '级别', dataIndex: 'level', width: 70 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'reason', title: '原因', dataIndex: 'reason', width: 220 },
  { key: 'triggered_at', title: '触发时间', dataIndex: 'triggered_at', width: 160 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 220 }
]

const activeRows = computed(() => rows.value.filter((row) => !row.recovered_at))

const stats = computed<readonly PayStatItem[]>(() => [
  { label: '开关总数', value: String(rows.value.length), unit: '个' },
  {
    label: '降级中',
    value: String(activeRows.value.length),
    unit: '个',
    tone: activeRows.value.length > 0 ? 'down' : 'neutral'
  },
  {
    label: '自动恢复',
    value: String(rows.value.filter((row) => row.auto_recover === 1).length),
    unit: '个'
  }
])

const events = computed<readonly PayTimelineEvent[]>(() => {
  const list: PayTimelineEvent[] = []
  for (const row of rows.value) {
    list.push({
      time: formatDateTime(row.triggered_at),
      title: `${row.switch_code} 降级（${row.level}）`,
      detail: `${row.scope_type} · ${row.scope_value} · ${row.reason ?? '未填原因'}`,
      tone: 'down'
    })
    if (row.recovered_at) {
      list.push({
        time: formatDateTime(row.recovered_at),
        title: `${row.switch_code} 已恢复`,
        detail: row.recover_reason ?? '未填恢复原因',
        tone: 'up'
      })
    }
  }
  return list.slice(0, 12)
})

const canDegradeSave = computed(
  () => draft.switch_code.trim() !== '' && draft.reason.trim().length >= 8
)

function statusText(row: RouteDegrade): string {
  return row.recovered_at ? '已恢复' : '降级中'
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  errorMessage.value = ''
  try {
    rows.value = await fetchRouteDegrades()
  } catch (caught) {
    rows.value = []
    errorMessage.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  draft.switch_code = ''
  draft.scope_type = 'CHANNEL'
  draft.scope_value = ''
  draft.level = 'L2'
  draft.reason = ''
  draft.auto_recover = '0'
  showForm.value = true
}

async function save(): Promise<void> {
  if (!canDegradeSave.value) {
    errorMessage.value = '开关编码必填，原因至少 8 个字'
    return
  }
  saving.value = true
  errorMessage.value = ''
  notify.value = ''
  try {
    await degradeRoute(
      {
        switch_code: draft.switch_code.trim(),
        scope_type: draft.scope_type,
        scope_value: draft.scope_value.trim(),
        level: draft.level,
        reason: draft.reason.trim(),
        auto_recover: Number(draft.auto_recover)
      },
      createIdempotencyKey()
    )
    showForm.value = false
    notify.value = `已降级 ${draft.switch_code}`
    await load()
  } catch (caught) {
    errorMessage.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function recover(row: Record<string, unknown>): Promise<void> {
  const id = Number(row['id'])
  const reason = (recoverReason[id] ?? '').trim()
  if (reason.length < 8) {
    errorMessage.value = '恢复原因至少 8 个字'
    return
  }
  if (!window.confirm(`确认恢复开关 ${String(row['switch_code'] ?? '')}？`)) return
  saving.value = true
  errorMessage.value = ''
  notify.value = ''
  try {
    await recoverRoute({ id, reason }, createIdempotencyKey())
    recoverReason[id] = ''
    notify.value = '已提交恢复'
    await load()
  } catch (caught) {
    errorMessage.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="pane">
    <p v-if="!canRead" class="page__info">当前账号没有降级记录读取权限。</p>
    <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
    <p v-if="notify" class="page__info">{{ notify }}</p>

    <template v-if="canRead">
      <PayStatStrip :items="stats" label="降级概览" />

      <div class="pane__actions">
        <button v-if="canDegrade" type="button" class="button" @click="openCreate">发起降级</button>
      </div>

      <section class="degrade-flow">
        <h3 class="pane__title">最近事件</h3>
        <PayTimeline :events="events" label="降级与恢复事件" empty-text="暂无降级事件" />
      </section>

      <PayDataTable
        :columns="columns"
        :rows="rows"
        row-key="id"
        :loading="loading"
        :error-text="errorMessage"
        empty-text="当前没有降级开关"
        empty-art
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'scope'">
            {{ record.scope_type }} · {{ record.scope_value || '全部' }}
          </span>
          <span v-else-if="column.key === 'status'">{{
            statusText(record as unknown as RouteDegrade)
          }}</span>
          <span v-else-if="column.key === 'triggered_at'">
            {{ formatDateTime(record.triggered_at as string | null) }}
          </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
        <template #actions="{ record }">
          <template v-if="canRecover && !record.recovered_at">
            <input
              v-model="recoverReason[Number(record.id)]"
              class="recover-input"
              placeholder="恢复原因（≥8 字）"
            />
            <button type="button" class="link-button" :disabled="saving" @click="recover(record)">
              恢复
            </button>
          </template>
          <span v-else-if="record.recovered_at" class="recovered">
            {{ formatDateTime(record.recovered_at as string | null) }}
          </span>
        </template>
      </PayDataTable>

      
    </template>

    <PayModal
      :open="showForm && canDegrade"
      title="应急降级开关"
      width="lg"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="save">
      <label class="field">
        <span>开关编码</span>
        <input v-model="draft.switch_code" placeholder="如 SWITCH_CHANNEL_A" />
      </label>
      <label class="field">
        <span>范围类型</span>
        <select v-model="draft.scope_type">
          <option value="CHANNEL">渠道</option>
          <option value="SOURCE">号源</option>
          <option value="SCENE">场景</option>
          <option value="TENANT">租户</option>
        </select>
      </label>
      <label class="field">
        <span>范围值</span>
        <input v-model="draft.scope_value" placeholder="如 WX / SRC_001；留空为全部" />
      </label>
      <label class="field">
        <span>降级级别</span>
        <select v-model="draft.level">
          <option value="L1">L1</option>
          <option value="L2">L2</option>
          <option value="L3">L3</option>
          <option value="L4">L4</option>
        </select>
      </label>
      <label class="field">
        <span>原因（≥8 字）</span>
        <input v-model="draft.reason" placeholder="如 渠道成功率连续 5 分钟低于阈值" />
      </label>
      <label class="field">
        <span>自动恢复</span>
        <select v-model="draft.auto_recover">
          <option value="0">人工恢复</option>
          <option value="1">自动恢复</option>
        </select>
      </label>
      <div class="form-actions">
        <button type="submit" class="button" :disabled="saving || !canDegradeSave">提交降级</button>
        <button type="button" class="button is-ghost" @click="showForm = false">取消</button>
      </div>
    </form>
    </PayModal>
  </div>
</template>

<style scoped>
.degrade-flow {
  padding: 14px 16px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.recover-input {
  width: 120px;
  height: 26px;
  padding: 0 8px;
  margin-right: 6px;
  font-size: 12px;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.recovered {
  color: var(--ink-3);
  font-size: 11px;
}
</style>
