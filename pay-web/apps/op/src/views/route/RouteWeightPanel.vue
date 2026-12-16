<script setup lang="ts">
import { computed, onMounted, reactive, ref 
} from 'vue'
import { createIdempotencyKey, formatDateTime, displayValue, statusLabel } from '@pos-web/shared'
import {
  PayBars,
  PayDataTable,
  PayStatStrip,
  type PayBarItem,
  type PayStatItem,
  type PayTableColumn,
  PayStatusTag,
  PayQueryForm,
  PayModal
} from '@pos-web/ui'
import { fetchRouteWeights, saveRouteWeight, type RouteWeight } from '@/api/route'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'

/** 号源权重：同场景内按权重分流，全 0 时保存禁用（等于没有分流依据）。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('route.weight.read')
const canWrite = auth.can('route.weight.write') && !readonly

const rows = ref<readonly RouteWeight[]>([])

/**
 * 列表筛选（关键字）。
 *
 * 接口不带筛选参数、全量返回，筛在页面内做 —— 走 `useListFilter`，
 * 13 个列表页共用同一套行为（trim、大小写、空态区分"本来就没有"与"筛没了"）。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } =
  useListFilter<RouteWeight>(rows, {
    searchable: (row) => [row.source_no, row.version],
    statusOf: (row) => row.status,
    statusOptions: ['ENABLED', 'DISABLED']
  })
const loading = ref(false)
const errorMessage = ref('')
const notify = ref('')
const saving = ref(false)
const showForm = ref(false)

const draft = reactive({
  source_no: '',
  weight: '',
  version: '',
  effective_from: '',
  status: 'ACTIVE'
})

const columns: readonly PayTableColumn[] = [
  { key: 'source_no', title: '号源号', dataIndex: 'source_no', width: 180 },
  { key: 'weight', title: '权重', dataIndex: 'weight', width: 100, align: 'right' },
  { key: 'version', title: '版本', dataIndex: 'version', width: 100 },
  { key: 'effective_from', title: '生效时间', dataIndex: 'effective_from', width: 170 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 80 }
]

const totalWeight = computed(() => rows.value.reduce((sum, row) => sum + (row.weight ?? 0), 0))

const stats = computed<readonly PayStatItem[]>(() => [
  { label: '号源数', value: String(rows.value.length), unit: '个' },
  { label: '权重合计', value: String(totalWeight.value) },
  {
    label: '零权重',
    value: String(rows.value.filter((row) => row.weight === 0).length),
    unit: '个',
    tone: 'warn'
  }
])

const bars = computed<readonly PayBarItem[]>(() =>
  rows.value.map((row) => ({
    label: row.source_no,
    value: row.weight,
    tone: row.weight === 0 ? 'warn' : 'up',
    hint: statusLabel('sourceStatus', row.status)
  }))
)

const canSave = computed(() => draft.source_no.trim() !== '' && Number(draft.weight) >= 0)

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
    rows.value = await fetchRouteWeights()
  } catch (caught) {
    rows.value = []
    errorMessage.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  draft.source_no = ''
  draft.weight = ''
  draft.version = ''
  draft.effective_from = ''
  draft.status = 'ACTIVE'
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  draft.source_no = String(row['source_no'] ?? '')
  draft.weight = String(row['weight'] ?? 0)
  draft.version = String(row['version'] ?? '')
  draft.effective_from = String(row['effective_from'] ?? '')
  draft.status = String(row['status'] ?? 'ACTIVE')
  showForm.value = true
}

async function save(): Promise<void> {
  if (!canSave.value) {
    errorMessage.value = '号源号必填，权重必须为非负整数'
    return
  }
  saving.value = true
  errorMessage.value = ''
  notify.value = ''
  try {
    await saveRouteWeight(
      {
        source_no: draft.source_no.trim(),
        weight: Number(draft.weight),
        version: draft.version || null,
        effective_from: draft.effective_from || null,
        status: draft.status
      },
      createIdempotencyKey()
    )
    showForm.value = false
    notify.value = `已保存 ${draft.source_no} 的权重`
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
    <p v-if="!canRead" class="page__info">当前账号没有路由权重读取权限。</p>
    <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
    <p v-if="notify" class="page__info">{{ notify }}</p>

    <template v-if="canRead">
      <PayStatStrip :items="stats" label="权重概览" />

      <section class="weight-visual">
        <h3 class="pane__title">权重分布</h3>
        <PayBars :items="bars" label="号源权重" empty-text="还没有权重配置" />
      </section>

      <div class="pane__actions">
        <button v-if="canWrite" type="button" class="button" @click="openCreate">
          新增 / 覆盖权重
        </button>
      </div>

            <PayQueryForm @search="() => {}" @reset="clearFilters">


        <label class="field">


          <span>关键字</span>


          <input


            v-model="filters.keyword"


            type="search"


            placeholder="号源编号 / 版本 / 状态"


            aria-label="按号源编号、版本或状态搜索"


          />


        </label>


      
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按状态筛选">
            <option value="">全部</option>
            <!-- 只列权重页实际会出现的两个态，避免通用字典里的同义项重复 -->
            <option value="ENABLED">启用</option>
            <option value="DISABLED">停用</option>
          </select>
        </label>
      </PayQueryForm>



      <p v-if="filteredOut" class="page__info">当前没有匹配的记录。可以清空关键字重试。</p>
<PayDataTable
      :searchable="false"
        :columns="columns"
        :rows="visibleRows"
        row-key="source_no"
        :loading="loading"
        :error-text="errorMessage"
        empty-text="还没有号源权重，先新增一条"
        empty-art
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'effective_from'">
            {{ formatDateTime(record.effective_from as string | null) }}
          </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="sourceStatus"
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
      title="路由权重配置"
      width="lg"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="save">
      <label class="field">
        <span>号源号</span>
        <input v-model="draft.source_no" placeholder="如 SRC_001" />
      </label>
      <label class="field">
        <span>权重</span>
        <input v-model="draft.weight" inputmode="numeric" placeholder="非负整数" />
      </label>
      <label class="field">
        <span>版本</span>
        <input v-model="draft.version" placeholder="如 v2026-12" />
      </label>
      <label class="field">
        <span>生效时间</span>
        <input v-model="draft.effective_from" placeholder="2026-12-31T23:59:59+08:00" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="draft.status">
          <option value="ACTIVE">生效</option>
          <option value="DISABLED">停用</option>
        </select>
      </label>
      <div class="form-actions">
        <button type="submit" class="button" :disabled="saving || !canSave">保存</button>
        <button type="button" class="button is-ghost" @click="showForm = false">取消</button>
      </div>
    </form>
    </PayModal>
  </div>
</template>

<style scoped>
.weight-visual {
  padding: 14px 16px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}
</style>
