<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, displayValue, statusLabel } from '@pos-web/shared'
import {DictText, PayQueryForm, PayDataTable, PayStatusTag, type PayTableColumn   , PayModal, } from '@pos-web/ui'
import { fetchChannelCategories, saveChannelCategory, type ChannelCategory } from '@/api/channel'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'

/** 行业类目（MCC）：费率区间、日限额、禁入标记。费率为接口原值，前端不换算。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('channel.category.read')
const canWrite = auth.can('channel.category.write') && !readonly

const rows = ref<readonly ChannelCategory[]>([])
const loading = ref(false)
const errorMessage = ref('')
const notify = ref('')
const saving = ref(false)
const showForm = ref(false)

const draft = reactive({
  category_code: '',
  category_name: '',
  mcc: '',
  parent_code: '',
  rate_floor: '',
  rate_cap: '',
  limit_daily: '',
  forbidden: '0',
  status: 'ACTIVE'
})

const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter<ChannelCategory>(
  rows,
  {
    searchable: (row) => [row.category_code, row.category_name, row.mcc],
    statusOf: (row) => row.status,
    statusOptions: ['ACTIVE', 'DISABLED']
  }
)

const columns: readonly PayTableColumn[] = [
  { key: 'category_code', title: '类目编码', dataIndex: 'category_code', width: 140 },
  { key: 'category_name', title: '类目名称', dataIndex: 'category_name', width: 160 },
  { key: 'mcc', title: 'MCC', dataIndex: 'mcc', width: 90 },
  { key: 'parent_code', title: '父类目', dataIndex: 'parent_code', width: 120 },
  { key: 'rate_floor', title: '费率下限', dataIndex: 'rate_floor', width: 100, align: 'right' },
  { key: 'rate_cap', title: '费率上限', dataIndex: 'rate_cap', width: 100, align: 'right' },
  { key: 'limit_daily', title: '日限额', dataIndex: 'limit_daily', width: 110, align: 'right' },
  { key: 'forbidden', title: '禁入', dataIndex: 'forbidden', width: 80 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 80 }
]

const topLevel = computed(() => rows.value.filter((row) => !row.parent_code).length)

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
    rows.value = await fetchChannelCategories()
  } catch (caught) {
    rows.value = []
    errorMessage.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  draft.category_code = ''
  draft.category_name = ''
  draft.mcc = ''
  draft.parent_code = ''
  draft.rate_floor = ''
  draft.rate_cap = ''
  draft.limit_daily = ''
  draft.forbidden = '0'
  draft.status = 'ACTIVE'
  showForm.value = true
}

function openEdit(row: Record<string, unknown>): void {
  draft.category_code = String(row['category_code'] ?? '')
  draft.category_name = String(row['category_name'] ?? '')
  draft.mcc = String(row['mcc'] ?? '')
  draft.parent_code = String(row['parent_code'] ?? '')
  draft.rate_floor = row['rate_floor'] == null ? '' : String(row['rate_floor'])
  draft.rate_cap = row['rate_cap'] == null ? '' : String(row['rate_cap'])
  draft.limit_daily = row['limit_daily'] == null ? '' : String(row['limit_daily'])
  draft.forbidden = String(row['forbidden'] ?? 0)
  draft.status = String(row['status'] ?? 'ACTIVE')
  showForm.value = true
}

async function save(): Promise<void> {
  if (!draft.category_code.trim() || !draft.category_name.trim()) {
    errorMessage.value = '类目编码与名称必填'
    return
  }
  saving.value = true
  errorMessage.value = ''
  notify.value = ''
  try {
    await saveChannelCategory(
      {
        category_code: draft.category_code.trim(),
        category_name: draft.category_name.trim(),
        mcc: draft.mcc || null,
        parent_code: draft.parent_code || null,
        rate_floor: draft.rate_floor === '' ? null : Number(draft.rate_floor),
        rate_cap: draft.rate_cap === '' ? null : Number(draft.rate_cap),
        limit_daily: draft.limit_daily === '' ? null : Number(draft.limit_daily),
        forbidden: Number(draft.forbidden),
        status: draft.status
      },
      createIdempotencyKey()
    )
    showForm.value = false
    notify.value = `已保存类目 ${draft.category_code}`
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
    <p v-if="!canRead" class="page__info">当前账号没有类目字典读取权限。</p>
    <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
    <p v-if="notify" class="page__info">{{ notify }}</p>

    <div class="cat-head">
      <p class="cat-note">
        共 {{ rows.length }} 个类目，其中一级
        {{ topLevel }} 个。费率为接口原值（整数），前端不做换算。
      </p>
      <button v-if="canWrite" type="button" class="button" @click="openCreate">新增类目</button>
    </div>

    
    <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="类目编码、名称或 MCC"
          aria-label="按类目编码、名称或 MCC 搜索"
        />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status" aria-label="按状态筛选">
          <option value="">全部状态</option>
          <option value="ACTIVE">{{ statusLabel('enableStatus', 'ACTIVE') }}</option>
          <option value="DISABLED">{{ statusLabel('enableStatus', 'DISABLED') }}</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="page__info">当前没有匹配的类目。可以清空关键字或放宽状态条件。</p>
    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="visibleRows"
      row-key="category_code"
      :state="canRead ? (rows.length > 0 ? 'ready' : 'empty') : 'forbidden'"
      :loading="loading"
      :error-text="errorMessage"
      empty-text="还没有类目，先新增一条"
      empty-art
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'forbidden'">
          {{ Number(record.forbidden) === 1 ? '禁入' : '可入网' }}
        </span>
        <span v-else-if="column.key === 'parent_code'">
          <DictText
            v-if="record.parent_code"
            kind="parentCategory"
            :code="String(record.parent_code)"
          />
          <span v-else>—（一级）</span>
        </span>
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record.status ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <DictText
          v-else-if="column.key === 'category_code'"
          kind="merchantCategory"
          :code="record['category_code'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>
      <template #actions="{ record }">
        <button v-if="canWrite" type="button" class="link-button" @click="openEdit(record)">
          编辑
        </button>
      </template>
    </PayDataTable>

    <PayModal
      :open="showForm && canWrite"
      title="行业类目配置"
      width="lg"
      @close="showForm = false"
    >
      <form class="form-grid" @submit.prevent="save">
      <label class="field">
        <span>类目编码</span>
        <input v-model="draft.category_code" placeholder="如 FOOD" />
      </label>
      <label class="field">
        <span>类目名称</span>
        <input v-model="draft.category_name" placeholder="如 餐饮" />
      </label>
      <label class="field">
        <span>MCC</span>
        <input v-model="draft.mcc" placeholder="如 5812" />
      </label>
      <label class="field">
        <span>父类目编码</span>
        <input v-model="draft.parent_code" placeholder="一级留空" />
      </label>
      <label class="field">
        <span>费率下限（原值）</span>
        <input v-model="draft.rate_floor" inputmode="numeric" />
      </label>
      <label class="field">
        <span>费率上限（原值）</span>
        <input v-model="draft.rate_cap" inputmode="numeric" />
      </label>
      <label class="field">
        <span>日限额</span>
        <input v-model="draft.limit_daily" inputmode="numeric" />
      </label>
      <label class="field">
        <span>是否禁入</span>
        <select v-model="draft.forbidden">
          <option value="0">可入网</option>
          <option value="1">禁入</option>
        </select>
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="draft.status">
          <option value="ACTIVE">启用</option>
          <option value="DISABLED">停用</option>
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

<style scoped>
.cat-head {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.cat-note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
