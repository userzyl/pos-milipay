<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { CrudPage, PayDataTable, PayModal, PayQueryForm, type PayTableColumn } from '@pos-web/ui'
import { session } from '@/stores/instance'
import {
  fetchRegions,
  saveRegion,
  setRegionStatus,
  REGION_LEVEL_LABEL,
  type RegionView
} from '@/api/region'

/**
 * 地区管理（平台治理 → 权限与配置 → 地区管理）。
 *
 * ## 为什么要有这个页面
 *
 * 「地区管理」是用户点名要的（对照 yudao 的「系统管理」一组）。
 * 但它不只是"补一个页面"——地区是全站地址类字段的唯一数据源：
 *   商户经营地址、门店所在城市、号源区域分配（决定交易走哪个号源）
 *
 * 没有标准化的省市区，这三处的值就是自由文本，
 * "按区域统计交易""按城市路由号源"都没法做。
 *
 * ## 三级用同一张表（不分成三页）
 *
 * 省市区是同构的（都有 code / name / level / parent_code / enabled），
 * 分成三个页面会造成三份几乎一样的代码。用 `level` 筛选 + 上级列来区分，
 * 一页就能管三级 —— 也便于看出"某个市下面到底有没有区县"。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('gov.region.read')
const canWrite = auth.can('gov.region.write') && !readonly

const rows = ref<readonly RegionView[]>([])
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')

const filters = reactive({ keyword: '', level: '' })

/** 表单弹窗。 */
const drawerOpen = ref(false)
const editingCode = ref<string | null>(null)
const saving = ref(false)
const formError = ref('')
const form = reactive({
  code: '',
  name: '',
  level: 1 as 1 | 2 | 3,
  parent_code: '',
  sort_no: 0,
  enabled: true,
  sar: false
})

const columns: readonly PayTableColumn[] = [
  { key: 'code', title: '地区代码', dataIndex: 'code', width: 120 },
  { key: 'name', title: '地区名称', dataIndex: 'name', width: 180 },
  { key: 'level', title: '层级', dataIndex: 'level', width: 110 },
  { key: 'parent_name', title: '上级地区', dataIndex: 'parent_name', width: 160 },
  { key: 'sort_no', title: '排序', dataIndex: 'sort_no', width: 80, align: 'right' },
  { key: 'enabled', title: '状态', dataIndex: 'enabled', width: 90 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 120 }
]

/** 按 id 查名称，用于「上级地区」列显示中文而不是代码。 */
const nameByCode = computed(() => new Map(rows.value.map((row) => [row.code, row.name])))

const visibleRows = computed(() => {
  const kw = filters.keyword.trim().toLowerCase()
  const lv = filters.level
  if (!kw && !lv) return rows.value
  return rows.value.filter((row) => {
    if (lv && String(row.level) !== lv) return false
    if (!kw) return true
    return row.name.toLowerCase().includes(kw) || row.code.includes(kw)
  })
})

/** 上级候选：选「市」时只能挂在省下，选「区县」时只能挂在市下。 */
const parentOptions = computed(() => {
  const wantLevel = form.level - 1
  if (wantLevel < 1) return []
  return rows.value.filter((row) => row.level === wantLevel)
})

const formTitle = computed(() => (editingCode.value ? '编辑地区' : '新增地区'))

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  listError.value = ''
  try {
    rows.value = await fetchRegions({})
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})

function openCreate(): void {
  editingCode.value = null
  form.code = ''
  form.name = ''
  form.level = 1
  form.parent_code = ''
  form.sort_no = rows.value.length + 1
  form.enabled = true
  form.sar = false
  formError.value = ''
  drawerOpen.value = true
}

function openEdit(row: RegionView): void {
  editingCode.value = row.code
  form.code = row.code
  form.name = row.name
  form.level = row.level
  form.parent_code = row.parent_code
  form.sort_no = row.sort_no
  form.enabled = row.enabled
  form.sar = row.sar
  formError.value = ''
  drawerOpen.value = true
}

/** 层级变了，上级选择要跟着清掉（否则会留下一个层级不匹配的上级）。 */
function onLevelChange(): void {
  form.parent_code = ''
}

async function submit(): Promise<void> {
  formError.value = ''
  if (!form.name.trim()) {
    formError.value = '地区名称必填。'
    return
  }
  if (!/^\d{6}$/.test(form.code.trim())) {
    formError.value = '地区代码必须是 6 位数字（国标行政区划代码）。'
    return
  }
  if (form.level > 1 && !form.parent_code) {
    formError.value = '市 / 区县必须选择上级地区。'
    return
  }

  saving.value = true
  try {
    await saveRegion(
      {
        code: form.code.trim(),
        name: form.name.trim(),
        level: form.level,
        parent_code: form.level === 1 ? '' : form.parent_code,
        enabled: form.enabled,
        sort_no: form.sort_no,
        sar: form.sar
      },
      createIdempotencyKey()
    )
    notice.value = `「${form.name.trim()}」已保存。`
    drawerOpen.value = false
    await load()
  } catch (caught) {
    formError.value = describeRequestError(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: RegionView): Promise<void> {
  actionError.value = ''
  try {
    await setRegionStatus(row.code, !row.enabled, createIdempotencyKey())
    notice.value = `「${row.name}」已${row.enabled ? '停用' : '启用'}。`
    await load()
  } catch (caught) {
    // 停用省时下面还有启用的市 → 后端会拒，这里要把原因原样带出来
    actionError.value = describeRequestError(caught)
  }
}

function resetFilters(): void {
  filters.keyword = ''
  filters.level = ''
}
</script>

<template>
  <CrudPage
    title="地区管理"
    description="省 / 市 / 区县三级行政区划。商户经营地址、门店所在城市、号源区域分配都以这里为准。"
  >
    <template #actions>
      <button v-if="canWrite" type="button" class="button" @click="openCreate">新增地区</button>
    </template>

    <p class="regions__warn">
      当前为示例行政区划数据（收录 6 个省的代表性城市与区县），用于验证级联选择与按区域筛选；
      正式环境由后端提供全量国标数据。
    </p>

    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayQueryForm :loading="loading" @search="() => {}" @reset="resetFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="地区名称或代码"
          aria-label="按地区名称或代码搜索"
        />
      </label>
      <label class="field">
        <span>层级</span>
        <select v-model="filters.level" aria-label="按层级筛选">
          <option value="">全部层级</option>
          <option value="1">省 / 直辖市</option>
          <option value="2">市</option>
          <option value="3">区 / 县</option>
        </select>
      </label>
    </PayQueryForm>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="visibleRows"
      row-key="code"
      :loading="loading"
      :error-text="listError"
      :state="listError ? 'error' : loading ? 'loading' : 'ready'"
      empty-text="暂无地区数据"
      @retry="load"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'level'">
          {{ REGION_LEVEL_LABEL[Number(record.level)] ?? '未知层级' }}
        </template>
        <template v-else-if="column.key === 'parent_name'">
          <!-- 上级显示中文名；查不到（例如上级已删）时退回显示代码 -->
          {{ nameByCode.get(String(record.parent_code)) ?? (record.parent_code || '—') }}
        </template>
        <template v-else-if="column.key === 'enabled'">
          <span class="regions__state" :class="record.enabled ? 'is-on' : 'is-off'">
            {{ record.enabled ? '启用' : '停用' }}
          </span>
        </template>
        <template v-else-if="column.key === 'code'">
          <code class="regions__code">{{ record.code }}</code>
        </template>
        <template v-else>{{ text }}</template>
      </template>

      <template #actions="{ record }">
        <template v-if="canWrite">
          <button type="button" class="link-button" @click="openEdit(record as unknown as RegionView)">
            编辑
          </button>
          <button
            type="button"
            class="link-button"
            @click="toggle(record as unknown as RegionView)"
          >
            {{ record.enabled ? '停用' : '启用' }}
          </button>
        </template>
      </template>
    </PayDataTable>

    <PayModal :open="drawerOpen" :title="formTitle" width="md" @close="drawerOpen = false">
      <form class="regions-form" @submit.prevent="submit">
        <label class="regions-form__field">
          <span>层级</span>
          <select v-model.number="form.level" :disabled="Boolean(editingCode)" @change="onLevelChange">
            <option :value="1">省 / 直辖市</option>
            <option :value="2">市</option>
            <option :value="3">区 / 县</option>
          </select>
          <small>层级创建后不可改：改层级会让下级地区全部失去归属。</small>
        </label>

        <label class="regions-form__field">
          <span>上级地区</span>
          <select v-model="form.parent_code" :disabled="form.level === 1">
            <option value="">{{ form.level === 1 ? '（省级无上级）' : '请选择上级地区' }}</option>
            <option v-for="item in parentOptions" :key="item.code" :value="item.code">
              {{ item.name }}（{{ item.code }}）
            </option>
          </select>
        </label>

        <label class="regions-form__field">
          <span>地区代码</span>
          <input
            v-model="form.code"
            :readonly="Boolean(editingCode)"
            placeholder="6 位国标代码，如 440100"
            inputmode="numeric"
          />
          <small>6 位国标行政区划代码：省 44 0000 / 市 4401 00 / 区县 440106。</small>
        </label>

        <label class="regions-form__field">
          <span>地区名称</span>
          <input v-model="form.name" placeholder="如：广州市" />
        </label>

        <label class="regions-form__field">
          <span>排序</span>
          <input v-model.number="form.sort_no" type="number" min="0" />
          <small>决定下拉里的展示顺序，小的在前。</small>
        </label>

        <label class="regions-form__field regions-form__field--inline">
          <input v-model="form.enabled" type="checkbox" />
          <span>启用（停用后新建地址的选择器里不再出现，历史地址仍能正确显示）</span>
        </label>

        <label class="regions-form__field regions-form__field--inline">
          <input v-model="form.sar" type="checkbox" />
          <span>港澳台（影响证件与地址填写规则）</span>
        </label>

        <p v-if="formError" class="regions-form__error" role="alert">{{ formError }}</p>

        <div class="regions-form__actions">
          <button type="button" class="btn" @click="drawerOpen = false">取消</button>
          <button type="submit" class="btn btn--primary" :disabled="saving">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </PayModal>
  </CrudPage>
</template>

<style scoped>
.regions__warn {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--ink-2);
  font-size: 12px;
  background: var(--surface-2);
  border-left: 3px solid var(--warn-ink, var(--ink-4));
  border-radius: var(--radius-sm);
}

.regions__state.is-on {
  color: var(--success-ink, var(--ink-1));
}

.regions__state.is-off {
  color: var(--ink-4);
}

.regions__code {
  color: var(--ink-3);
  font-family: ui-monospace, monospace;
  font-size: 12px;
}

.regions-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.regions-form__field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}

.regions-form__field input,
.regions-form__field select {
  padding: 6px 8px;
  border: 1px solid var(--line-1);
  border-radius: var(--radius-sm);
}

.regions-form__field small {
  color: var(--ink-4);
  font-size: 11px;
}

.regions-form__field--inline {
  flex-direction: row;
  gap: 8px;
  align-items: flex-start;
}

.regions-form__field--inline input {
  margin-top: 3px;
}

.regions-form__error {
  margin: 0;
  color: var(--error-ink, var(--ink-1));
  font-size: 12px;
}

.regions-form__actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}

.btn--primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
