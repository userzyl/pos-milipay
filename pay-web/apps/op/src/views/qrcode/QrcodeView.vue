<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, dictOptions, statusLabel } from '@pos-web/shared'
import {
  CrudPage,
  PayDataTable,
  PayModal,
  PayQueryForm,
  PayStatusTag,
  type PayTableColumn
} from '@pos-web/ui'
import { session } from '@/stores/instance'
import {
  batchCreateQrcodes,
  createQrcode,
  downloadQrcodes,
  fetchQrcodes,
  setQrcodeStatus,
  type QrcodeView
} from '@/api/qrcode'
import { useListFilter } from '@/composables/useListFilter'

/**
 * 收款码管理（线下收单入口）。
 *
 * ## 为什么固定码与动态码要放一页而不是两个菜单
 *
 * 它们是同一个实体的两种形态（`qrcode_type`），列几乎一样，
 * 差别只在「金额从哪来」：固定码顾客输入、动态码由订单决定。
 * 拆两页会造成两份几乎一样的表格与筛选；一页靠类型区分，还便于看
 * "某个门店既有固定码又有动态码"这种实际情况。
 *
 * ## 三条业务约束（后端的硬规则，页面要先解释清楚）
 *
 * 1. **必须绑定号源**：扫这个码的每一笔钱都走该号源的额度与费率。不绑等于不知道钱走哪。
 * 2. **同一门店 + 同一号源下不允许重复的固定码**：固定码是贴出来的实体，
 *    重复会有两张贴纸指向同一收银点，对账分不清顾客扫的是哪张。
 * 3. **已失效的动态码不能重新启用**：失效是过期（系统行为），只能重新生成。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('qrcode.read')
const canWrite = auth.can('qrcode.write') && !readonly

const rows = ref<readonly QrcodeView[]>([])
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')

const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter(
  rows,
  {
    searchable: (row) => [row.code_no, row.mch_no, row.mch_name, row.store_name, row.source_no],
    statusOf: (row) => row.status,
    statusOptions: ['ACTIVE', 'DISABLED', 'EXPIRED', 'PENDING']
  }
)

const columns: readonly PayTableColumn[] = [
  { key: 'code_no', title: '码编号', dataIndex: 'code_no', width: 150 },
  { key: 'qrcode_type', title: '类型', dataIndex: 'qrcode_type', width: 100 },
  { key: 'mch_name', title: '商户', dataIndex: 'mch_name', width: 160 },
  { key: 'store_name', title: '门店', dataIndex: 'store_name', width: 140 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'source_no', title: '绑定号源', dataIndex: 'source_no', width: 120 },
  { key: 'created_at', title: '创建时间', dataIndex: 'created_at', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 150 }
]

/* ── 生成弹窗（单个） ─────────────────────────────────────────── */
const createOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const form = reactive({
  qrcode_type: 'FIXED',
  mch_no: '',
  store_name: '',
  source_no: ''
})

/* ── 批量生成弹窗 ─────────────────────────────────────────────── */
const batchOpen = ref(false)
const batchForm = reactive({
  qrcode_type: 'FIXED',
  count: 10,
  mch_no: '',
  store_name: '',
  source_no: ''
})
const batchError = ref('')

const typeOptions = computed(() => dictOptions('qrcodeType'))
const statusOptions = computed(() => dictOptions('qrcodeStatus'))

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  listError.value = ''
  try {
    rows.value = await fetchQrcodes({})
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
  form.qrcode_type = 'FIXED'
  form.mch_no = ''
  form.store_name = ''
  form.source_no = ''
  formError.value = ''
  createOpen.value = true
}

function openBatch(): void {
  batchForm.qrcode_type = 'FIXED'
  batchForm.count = 10
  batchForm.mch_no = ''
  batchForm.store_name = ''
  batchForm.source_no = ''
  batchError.value = ''
  batchOpen.value = true
}

async function submitCreate(): Promise<void> {
  formError.value = ''
  if (!form.mch_no.trim()) {
    formError.value = '必须选择商户：收款码要落到具体商户名下。'
    return
  }
  if (!form.source_no.trim()) {
    formError.value = '必须绑定号源：扫这个码的每一笔钱都走该号源的额度与费率。'
    return
  }
  saving.value = true
  try {
    await createQrcode(
      {
        qrcode_type: form.qrcode_type,
        mch_no: form.mch_no.trim(),
        store_name: form.store_name.trim(),
        source_no: form.source_no.trim()
      },
      createIdempotencyKey()
    )
    notice.value = '收款码已生成，当前为「待激活」：打印/贴出后再启用即可收款。'
    createOpen.value = false
    await load()
  } catch (caught) {
    formError.value = describeRequestError(caught)
  } finally {
    saving.value = false
  }
}

async function submitBatch(): Promise<void> {
  batchError.value = ''
  const count = Number(batchForm.count)
  if (!Number.isSafeInteger(count) || count < 1) {
    batchError.value = '批量生成数量必须是正整数。'
    return
  }
  if (count > 200) {
    batchError.value = '单次批量生成不超过 200 个（多了要先分批，便于核对）。'
    return
  }
  if (!batchForm.mch_no.trim() || !batchForm.source_no.trim()) {
    batchError.value = '批量生成同样需要选商户与绑定号源。'
    return
  }
  saving.value = true
  try {
    const result = await batchCreateQrcodes(
      {
        qrcode_type: batchForm.qrcode_type,
        count,
        mch_no: batchForm.mch_no.trim(),
        store_name: batchForm.store_name.trim(),
        source_no: batchForm.source_no.trim()
      },
      createIdempotencyKey()
    )
    notice.value = `已批量生成 ${result.created.length} 个收款码（待激活）。`
    batchOpen.value = false
    await load()
  } catch (caught) {
    batchError.value = describeRequestError(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: QrcodeView): Promise<void> {
  actionError.value = ''
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  try {
    await setQrcodeStatus(row.code_no, next, createIdempotencyKey())
    notice.value = `「${row.code_no}」已${next === 'ACTIVE' ? '启用' : '停用'}。`
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function onDownload(row: QrcodeView): Promise<void> {
  actionError.value = ''
  try {
    const result = await downloadQrcodes([row.code_no], createIdempotencyKey())
    notice.value = `已生成下载包 ${result.file_name}（${result.count} 个码）。`
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

function resetFilters(): void {
  clearFilters()
}
</script>

<template>
  <CrudPage
    title="收款码管理"
    description="线下收单入口。固定码贴收银台（金额顾客输入），动态码按单生成（金额由订单决定）。每个码都要绑定号源。"
  >
    <template #actions>
      <button v-if="canWrite" type="button" class="button" @click="openCreate">生成收款码</button>
      <button v-if="canWrite" type="button" class="button" @click="openBatch">批量生成</button>
    </template>

    <p v-if="!canRead" class="page__info" role="status">
      当前账号没有收款码读取权限（qrcode.read），入口不显示。
    </p>

    <template v-else>
      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
      <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

      <PayQueryForm :loading="loading" @search="() => {}" @reset="resetFilters">
        <label class="field">
          <span>关键字</span>
          <input
            v-model="filters.keyword"
            type="search"
            placeholder="码编号 / 商户 / 门店 / 号源"
            aria-label="按码编号、商户、门店或号源搜索"
          />
        </label>
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按状态筛选">
            <option value="">全部状态</option>
            <option v-for="item in statusOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </label>
      </PayQueryForm>

      <p v-if="filteredOut" class="page__info">
        当前没有匹配的收款码。可以清空关键字或放宽状态条件。
      </p>

      <PayDataTable
      :searchable="false"
        :columns="columns"
        :rows="visibleRows"
        row-key="code_no"
        :loading="loading"
        :error-text="listError"
        :state="listError ? 'error' : loading ? 'loading' : 'ready'"
        empty-text="还没有收款码。点右上角「生成收款码」创建第一个。"
        @retry="load"
      >
        <template #bodyCell="{ column, record, text }">
          <template v-if="column.key === 'qrcode_type'">
            {{ statusLabel('qrcodeType', String(record.qrcode_type ?? '')) }}
          </template>
          <template v-else-if="column.key === 'status'">
            <PayStatusTag dict="qrcodeStatus" :code="String(record.status ?? '')" />
          </template>
          <template v-else>{{ text }}</template>
        </template>

        <template #actions="{ record }">
          <button type="button" class="link-button" @click="onDownload(record as unknown as QrcodeView)">
            下载
          </button>
          <button
            v-if="canWrite && record.status !== 'EXPIRED'"
            type="button"
            class="link-button"
            @click="toggle(record as unknown as QrcodeView)"
          >
            {{ record.status === 'ACTIVE' ? '停用' : '启用' }}
          </button>
        </template>
      </PayDataTable>
    </template>

    <!-- 生成单个收款码 -->
    <PayModal :open="createOpen" title="生成收款码" width="md" @close="createOpen = false">
      <form class="qr-form" @submit.prevent="submitCreate">
        <label class="qr-form__field">
          <span>类型</span>
          <select v-model="form.qrcode_type">
            <option v-for="item in typeOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
          <small>固定码贴收银台、长期有效；动态码按单生成、金额由订单决定。</small>
        </label>
        <label class="qr-form__field">
          <span>商户号</span>
          <input v-model="form.mch_no" placeholder="如 M202600001" />
          <small>码必须落到具体商户名下，否则收款无法入账。</small>
        </label>
        <label class="qr-form__field">
          <span>门店</span>
          <input v-model="form.store_name" placeholder="如 人民路旗舰店" />
        </label>
        <label class="qr-form__field">
          <span>绑定号源</span>
          <input v-model="form.source_no" placeholder="如 S-WX-001" />
          <small>扫这个码的每一笔钱都走该号源的额度与费率。</small>
        </label>
        <p v-if="formError" class="qr-form__error" role="alert">{{ formError }}</p>
        <div class="qr-form__actions">
          <button type="button" class="btn" @click="createOpen = false">取消</button>
          <button type="submit" class="btn btn--primary" :disabled="saving || !canWrite">
            {{ saving ? '生成中…' : '生成' }}
          </button>
        </div>
      </form>
    </PayModal>

    <!-- 批量生成 -->
    <PayModal :open="batchOpen" title="批量生成收款码" width="md" @close="batchOpen = false">
      <form class="qr-form" @submit.prevent="submitBatch">
        <label class="qr-form__field">
          <span>类型</span>
          <select v-model="batchForm.qrcode_type">
            <option v-for="item in typeOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </label>
        <label class="qr-form__field">
          <span>数量</span>
          <input v-model.number="batchForm.count" type="number" min="1" max="200" />
          <small>单次最多 200 个；每个码会按门店自动编号。</small>
        </label>
        <label class="qr-form__field">
          <span>商户号</span>
          <input v-model="batchForm.mch_no" placeholder="如 M202600001" />
        </label>
        <label class="qr-form__field">
          <span>门店前缀</span>
          <input v-model="batchForm.store_name" placeholder="如 人民路旗舰店" />
        </label>
        <label class="qr-form__field">
          <span>绑定号源</span>
          <input v-model="batchForm.source_no" placeholder="如 S-WX-001" />
        </label>
        <p v-if="batchError" class="qr-form__error" role="alert">{{ batchError }}</p>
        <div class="qr-form__actions">
          <button type="button" class="btn" @click="batchOpen = false">取消</button>
          <button type="submit" class="btn btn--primary" :disabled="saving || !canWrite">
            {{ saving ? '生成中…' : '批量生成' }}
          </button>
        </div>
      </form>
    </PayModal>
  </CrudPage>
</template>

<style scoped>
.qr-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.qr-form__field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}

.qr-form__field input,
.qr-form__field select {
  padding: 6px 8px;
  border: 1px solid var(--line-1);
  border-radius: var(--radius-sm);
}

.qr-form__field small {
  color: var(--ink-4);
  font-size: 11px;
}

.qr-form__error {
  margin: 0;
  color: var(--error-ink, var(--ink-1));
  font-size: 12px;
}

.qr-form__actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}

.btn--primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
