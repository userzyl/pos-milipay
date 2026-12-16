<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, dictOptions, statusLabel } from '@pos-web/shared'
import {
  PayDataTable,
  PayDetailPanel,
  PayModal,
  PayQueryForm,
  PayStatStrip,
  PayStatusTag,
  type PayDetailItem,
  type PayStatItem,
  type PayTableColumn
} from '@pos-web/ui'
import {
  closeTenant,
  createTenant,
  deleteTenant,
  fetchPlans,
  fetchTenantDetail,
  fetchTenants,
  updateTenant,
  type SaasPlan,
  type TenantLifecycle,
  type TenantSaveRequest
} from '@/api/saas'
import { session } from '@/stores/instance'
import ExportButton from '@/components/ExportButton.vue'

/**
 * P-OP-14 租户管理（saas.tenant.page）。
 *
 * 对齐通用后台（yudao 租户管理 + 租户套餐关系）的增删改查：
 *   租户 → 绑定套餐（saas_plan，含套餐菜单权限菜单范围）→ 角色授权做减法。
 * 列表支持按租户编号 / 名称 / 联系人搜索、按状态与套餐筛选；
 * 新增与修改通过居中弹窗完成，删除与注销均需二次确认。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('saas.tenant.page')
const canDetail = auth.can('saas.tenant.detail')
const canCreate = auth.can('saas.tenant.create') && !readonly
const canUpdate = auth.can('saas.tenant.update') && !readonly
const canDelete = auth.can('saas.tenant.delete') && !readonly
const canClose = auth.can('saas.tenant.close') && !readonly

const filters = reactive({ tenant_id: '', status: '', plan_no: '', keyword: '' })
const {
  rows,
  status: listStatus,
  errorMessage,
  total,
  page,
  pageSize,
  load,
  search,
  reset,
  setPage,
  afterDelete
} = usePagedList<TenantLifecycle>(fetchTenants)

const plans = ref<readonly SaasPlan[]>([])
const detail = ref<TenantLifecycle | null>(null)
const detailLoading = ref(false)
const actionError = ref('')
const notice = ref('')

const tableState = computed(() => (canPage ? listStatus.value : 'forbidden'))

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const active = all.filter((row) => row.status === 'ACTIVE').length
  const trial = all.filter((row) => row.status === 'TRIAL').length
  const risk = all.filter((row) => row.status === 'ARREARS' || row.status === 'FROZEN').length
  return [
    {
      label: '租户总数',
      value: String(total.value),
      unit: '个',
      hint: '按当前筛选条件由服务端统计'
    },
    { label: '本页正式', value: String(active), unit: '个', tone: active > 0 ? 'up' : 'neutral' },
    { label: '本页试用', value: String(trial), unit: '个', tone: trial > 0 ? 'warn' : 'neutral' },
    { label: '本页欠费/冻结', value: String(risk), unit: '个' }
  ]
})

const columns: readonly PayTableColumn[] = [
  { key: 'tenant_id', title: '租户编号', dataIndex: 'tenant_id', width: 100, priority: 1 },
  { key: 'tenant_name', title: '租户名', dataIndex: 'tenant_name', width: 180, priority: 1 },
  { key: 'plan_no', title: '租户套餐', dataIndex: 'plan_no', width: 130, priority: 1 },
  { key: 'tenant_type', title: '租户类型', dataIndex: 'tenant_type', width: 100, priority: 2 },
  { key: 'contact_name', title: '联系人', dataIndex: 'contact_name', width: 90, priority: 2 },
  { key: 'contact_mobile', title: '联系手机', dataIndex: 'contact_mobile', width: 120, priority: 3 },
  { key: 'account_count', title: '账号额度', dataIndex: 'account_count', width: 90, align: 'right', priority: 3 },
  { key: 'expire_at', title: '过期时间', dataIndex: 'expire_at', width: 150, priority: 2 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90, priority: 1 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 210, priority: 1 }
]

const planLabelMap = computed(() => {
  const map = new Map<string, string>()
  for (const plan of plans.value) {
    map.set(plan.plan_no, plan.plan_name)
  }
  return map
})

function planLabel(planNo: string | null | undefined): string {
  if (!planNo) return '未绑定套餐'
  return planLabelMap.value.get(planNo) ?? statusLabel('saasPlan', planNo)
}

const planOptions = computed(() =>
  plans.value.filter((plan) => plan.status === 'ACTIVE')
)

const detailItems = computed<readonly PayDetailItem[]>(() => {
  const value = detail.value
  if (!value) return []
  return [
    { label: '生命周期号', value: value.lifecycle_no },
    { label: '租户编号', value: value.tenant_id },
    { label: '租户名称', value: value.tenant_name || '—' },
    { label: '租户类型', value: statusLabel('tenantType', value.tenant_type) },
    { label: '状态', value: statusLabel('tenant', value.status) },
    { label: '租户套餐', value: planLabel(value.plan_no) },
    { label: '联系人', value: value.contact_name || '—' },
    { label: '联系手机', value: value.contact_mobile || '—' },
    {
      label: '账号额度',
      value: value.account_count === null || value.account_count === undefined ? '不限' : String(value.account_count)
    },
    { label: '套餐到期', value: formatDateTime(value.expire_at) },
    { label: '归属商务', value: value.owner_staff || '—' },
    { label: '试用开始', value: formatDateTime(value.trial_start_at) },
    { label: '试用到期', value: formatDateTime(value.trial_end_at) },
    { label: '转正时间', value: formatDateTime(value.activated_at) },
    { label: '欠费开始', value: formatDateTime(value.arrears_since) },
    { label: '冻结时间', value: formatDateTime(value.frozen_at) },
    { label: '注销时间', value: formatDateTime(value.closed_at) },
    { label: '数据清除到期', value: formatDateTime(value.purge_due_at) },
    { label: '注销原因', value: value.close_reason || '—' },
    { label: '备注', value: value.remark || '—' }
  ]
})

function queryParams() {
  return {
    tenant_id: filters.tenant_id || undefined,
    status: filters.status || undefined,
    plan_no: filters.plan_no || undefined,
    keyword: filters.keyword || undefined
  }
}

function onSearch(): void {
  actionError.value = ''
  void search(queryParams())
}

function onReset(): void {
  filters.tenant_id = ''
  filters.status = ''
  filters.plan_no = ''
  filters.keyword = ''
  actionError.value = ''
  void reset()
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function loadPlans(): Promise<void> {
  try {
    plans.value = await fetchPlans()
  } catch {
    // 套餐下拉失败不阻塞租户列表；表格仍可显示租户自身字段。
    plans.value = []
  }
}

async function openDetail(row: Record<string, unknown>): Promise<void> {
  detailLoading.value = true
  actionError.value = ''
  try {
    detail.value = await fetchTenantDetail(String(row['tenant_id'] ?? ''))
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    detailLoading.value = false
  }
}

/* ── 租户新增 / 修改弹窗 ─────────────────────────────────── */
const formOpen = ref(false)
const editing = ref<TenantLifecycle | null>(null)
const formSaving = ref(false)
const formError = ref('')
const form = reactive({
  tenant_id: '',
  tenant_name: '',
  tenant_type: 'MERCHANT',
  plan_no: '',
  contact_name: '',
  contact_mobile: '',
  account_count: '',
  expire_at: '',
  trial_end: '',
  onboard_channel: 'SELF',
  owner_staff: '',
  remark: ''
})

const tenantTypeOptions = dictOptions('tenantType')
const onboardOptions = [
  { value: 'SELF', label: '自助注册' },
  { value: 'SALES', label: '商务代开' },
  { value: 'IMPORT', label: '批量导入' }
]

function toInputTime(value: string | null | undefined): string {
  if (!value) return ''
  return value.replace(' ', 'T').slice(0, 16)
}

function fromInputTime(value: string): string | null {
  if (!value.trim()) return null
  return value.length === 16 ? `${value}:00` : value
}

function resetForm(): void {
  form.tenant_id = ''
  form.tenant_name = ''
  form.tenant_type = 'MERCHANT'
  form.plan_no = ''
  form.contact_name = ''
  form.contact_mobile = ''
  form.account_count = ''
  form.expire_at = ''
  form.trial_end = ''
  form.onboard_channel = 'SELF'
  form.owner_staff = ''
  form.remark = ''
  formError.value = ''
}

function openCreate(): void {
  if (!canCreate) return
  editing.value = null
  resetForm()
  formOpen.value = true
}

function openEdit(row: Record<string, unknown>): void {
  if (!canUpdate) return
  const tenantId = String(row['tenant_id'] ?? '')
  const current = rows.value.find((item) => item.tenant_id === tenantId) ?? null
  editing.value = current
  resetForm()
  form.tenant_id = tenantId
  form.tenant_name = current?.tenant_name ?? String(row['tenant_name'] ?? '')
  form.tenant_type = current?.tenant_type ?? String(row['tenant_type'] ?? 'MERCHANT')
  form.plan_no = current?.plan_no ?? String(row['plan_no'] ?? '')
  form.contact_name = current?.contact_name ?? ''
  form.contact_mobile = current?.contact_mobile ?? ''
  form.account_count =
    current?.account_count === null || current?.account_count === undefined
      ? ''
      : String(current.account_count)
  form.expire_at = toInputTime(current?.expire_at)
  form.trial_end = toInputTime(current?.trial_end_at)
  form.onboard_channel = current?.onboard_channel || 'SELF'
  form.owner_staff = current?.owner_staff ?? ''
  form.remark = current?.remark ?? ''
  formOpen.value = true
}

function buildPayload(): TenantSaveRequest | null {
  const tenantId = form.tenant_id.trim()
  const tenantName = form.tenant_name.trim()
  if (!tenantId) {
    formError.value = '请填写租户编号'
    return null
  }
  if (!tenantName) {
    formError.value = '请填写租户名称'
    return null
  }
  let accountCount: number | null = null
  if (form.account_count.trim()) {
    const parsed = Number(form.account_count)
    if (!Number.isSafeInteger(parsed) || parsed < 0) {
      formError.value = '账号额度必须是非负整数'
      return null
    }
    accountCount = parsed
  }
  if (form.contact_mobile.trim() && !/^[0-9+\-\s]{6,20}$/.test(form.contact_mobile.trim())) {
    formError.value = '联系手机格式不正确'
    return null
  }
  return {
    tenant_id: tenantId,
    tenant_name: tenantName,
    tenant_type: form.tenant_type || 'MERCHANT',
    plan_no: form.plan_no || null,
    contact_name: form.contact_name.trim() || null,
    contact_mobile: form.contact_mobile.trim() || null,
    account_count: accountCount,
    expire_at: fromInputTime(form.expire_at),
    trial_end: fromInputTime(form.trial_end),
    onboard_channel: form.onboard_channel || 'SELF',
    owner_staff: form.owner_staff.trim() || null,
    remark: form.remark.trim() || null
  }
}

async function save(): Promise<void> {
  if (!editing.value && !canCreate) return
  if (editing.value && !canUpdate) return
  formError.value = ''
  const payload = buildPayload()
  if (!payload) return
  formSaving.value = true
  actionError.value = ''
  try {
    if (editing.value) {
      await updateTenant(payload, createIdempotencyKey())
      notice.value = `已修改租户「${payload.tenant_name}」。`
    } else {
      await createTenant(payload, createIdempotencyKey())
      notice.value = `已新增租户「${payload.tenant_name}」，初始状态为试用中。`
    }
    formOpen.value = false
    editing.value = null
    await load()
  } catch (caught) {
    formError.value = errorOf(caught)
  } finally {
    formSaving.value = false
  }
}

async function removeTenant(row: Record<string, unknown>): Promise<void> {
  if (!canDelete) return
  const tenantId = String(row['tenant_id'] ?? '')
  const name = String(row['tenant_name'] ?? tenantId)
  if (!window.confirm(`确定删除租户「${name}」？该操作不可恢复。`)) return
  actionError.value = ''
  try {
    await deleteTenant(tenantId, createIdempotencyKey())
    notice.value = `已删除租户「${name}」。`
    const rolled = await afterDelete(rows.value.length - 1)
    if (!rolled) await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

async function close(row: Record<string, unknown>): Promise<void> {
  const tenantId = String(row['tenant_id'] ?? '')
  const approvalNo = window.prompt(`注销租户 ${tenantId}，请输入审批单号`)
  if (!approvalNo) return
  actionError.value = ''
  try {
    await closeTenant({ tenant_id: tenantId, approval_no: approvalNo }, createIdempotencyKey())
    notice.value = `已提交租户「${tenantId}」注销。`
    await load()
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}

onMounted(() => {
  void load()
  void loadPlans()
})
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">租户管理</h1>
        <p class="page__hint">
          租户查询、新增、修改、删除与注销；租户套餐决定可开放的菜单范围（套餐菜单权限 ∩ 角色授权）。
        </p>
      </div>
      <div class="page__actions">
        <ExportButton
          path="/v1/admin/govern/tenants/export"
          permission="saas.tenant.export"
          export-type="租户"
          label="导出租户"
          :query="{ status: filters.status || undefined }"
        />
        <button v-if="canCreate" type="button" class="primary-button" @click="openCreate">
          新增租户
        </button>
      </div>
    </header>

    <PayStatStrip :items="stats" label="租户概览" />

    <PayQueryForm :loading="listStatus === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>租户编号</span>
        <input v-model="filters.tenant_id" placeholder="精确匹配" />
      </label>
      <label class="field">
        <span>关键字</span>
        <input v-model="filters.keyword" placeholder="租户名 / 联系人 / 手机" />
      </label>
      <label class="field">
        <span>租户套餐</span>
        <select v-model="filters.plan_no">
          <option value="">全部套餐</option>
          <option v-for="plan in plans" :key="plan.plan_no" :value="plan.plan_no">
            {{ plan.plan_name }}（{{ plan.plan_no }}）
          </option>
        </select>
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status">
          <option value="">全部</option>
          <option value="TRIAL">试用</option>
          <option value="ACTIVE">正式</option>
          <option value="ARREARS">欠费</option>
          <option value="FROZEN">冻结</option>
          <option value="CLOSED">注销</option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="notice" class="page__notice" role="status">{{ notice }}</p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <PayDetailPanel
      v-if="detail"
      title="租户详情"
      :items="detailItems"
      :loading="detailLoading"
      @close="detail = null"
    />

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="rows"
      row-key="tenant_id"
      :state="tableState"
      :loading="listStatus === 'loading'"
      :error-text="errorMessage"
      empty-text="暂无租户"
      empty-art
      :total="total"
      :page="page"
      :page-size="pageSize"
      @retry="load"
      @page-change="setPage"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'tenant_id'">
          <span class="cell-code">{{ record['tenant_id'] }}</span>
        </template>
        <template v-else-if="column.key === 'tenant_name'">
          {{ record['tenant_name'] || '—' }}
        </template>
        <template v-else-if="column.key === 'plan_no'">
          <span class="plan-tag">{{ planLabel(record['plan_no'] as string | null | undefined) }}</span>
        </template>
        <template v-else-if="column.key === 'tenant_type'">
          <PayStatusTag dict="tenantType" :code="String(record['tenant_type'] ?? '')" />
        </template>
        <template v-else-if="column.key === 'account_count'">
          {{ record['account_count'] === null || record['account_count'] === undefined ? '不限' : record['account_count'] }}
        </template>
        <template v-else-if="column.key === 'expire_at'">
          {{ formatDateTime(record['expire_at'] as string | null | undefined) }}
        </template>
        <template v-else-if="column.key === 'status'">
          <PayStatusTag kind="tenant" :code="String(record['status'] ?? '')" />
        </template>
        <template v-else>
          {{ record[column.key] || '—' }}
        </template>
      </template>

      <template #actions="{ record }">
        <button v-if="canDetail" type="button" class="link-button" @click="openDetail(record)">
          详情
        </button>
        <button v-if="canUpdate" type="button" class="link-button" @click="openEdit(record)">
          修改
        </button>
        <button
          v-if="canDelete"
          type="button"
          class="link-button is-danger"
          @click="removeTenant(record)"
        >
          删除
        </button>
        <button
          v-if="canClose && record['status'] !== 'CLOSED'"
          type="button"
          class="link-button is-danger"
          @click="close(record)"
        >
          注销
        </button>
      </template>
    </PayDataTable>

    <!-- 租户新增 / 修改 -->
    <PayModal
      :open="formOpen"
      :title="editing ? `修改租户 · ${editing.tenant_id}` : '新增租户'"
      :subtitle="editing ? '只修改档案字段；生命周期状态由状态流转与注销流程控制。' : '初始状态为试用中（TRIAL），可通过套餐绑定菜单权限。'"
      width="lg"
      @close="formOpen = false"
    >
      <form class="tenant-form" @submit.prevent="save">
        <label class="form-field">
          <span>租户编号 <em>*</em></span>
          <input
            v-model="form.tenant_id"
            :disabled="Boolean(editing)"
            maxlength="32"
            placeholder="如 T202600001"
          />
        </label>
        <label class="form-field">
          <span>租户名称 <em>*</em></span>
          <input v-model="form.tenant_name" maxlength="128" placeholder="如 张三餐饮管理有限公司" />
        </label>
        <label class="form-field">
          <span>租户套餐</span>
          <select v-model="form.plan_no">
            <option value="">暂不绑定套餐</option>
            <option v-for="plan in planOptions" :key="plan.plan_no" :value="plan.plan_no">
              {{ plan.plan_name }}（{{ plan.plan_no }}）
            </option>
          </select>
        </label>
        <label class="form-field">
          <span>租户类型</span>
          <select v-model="form.tenant_type">
            <option v-for="item in tenantTypeOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </label>
        <label class="form-field">
          <span>联系人</span>
          <input v-model="form.contact_name" maxlength="64" placeholder="联系人姓名" />
        </label>
        <label class="form-field">
          <span>联系手机</span>
          <input v-model="form.contact_mobile" maxlength="32" placeholder="如 13800138000" />
        </label>
        <label class="form-field">
          <span>账号额度</span>
          <input v-model="form.account_count" inputmode="numeric" placeholder="不填表示不限" />
        </label>
        <label class="form-field">
          <span>套餐过期时间</span>
          <input v-model="form.expire_at" type="datetime-local" />
        </label>
        <label class="form-field">
          <span>试用结束时间</span>
          <input v-model="form.trial_end" type="datetime-local" />
        </label>
        <label class="form-field">
          <span>获客渠道</span>
          <select v-model="form.onboard_channel">
            <option v-for="item in onboardOptions" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </label>
        <label class="form-field">
          <span>归属商务</span>
          <input v-model="form.owner_staff" maxlength="64" placeholder="可选" />
        </label>
        <label class="form-field form-field--wide">
          <span>备注</span>
          <textarea v-model="form.remark" rows="2" maxlength="256" placeholder="变更说明 / 备注（可选）" />
        </label>
        <p v-if="formError" class="form-error form-field--wide" role="alert">{{ formError }}</p>
        <div class="form-actions form-field--wide">
          <button type="button" class="button-ghost" :disabled="formSaving" @click="formOpen = false">
            取消
          </button>
          <button
            type="submit"
            class="primary-button"
            :disabled="formSaving || (editing ? !canUpdate : !canCreate)"
          >
            {{ formSaving ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </PayModal>
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  gap: 16px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}

.page__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.page__title {
  margin: 0;
  font-size: 22px;
}

.page__hint {
  max-width: 760px;
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: 13px;
  line-height: 1.6;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--ink-3);
  font-size: 12px;
}

.field input,
.field select,
.form-field input,
.form-field select,
.form-field textarea {
  height: 34px;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.field input:focus,
.field select:focus,
.form-field input:focus,
.form-field select:focus,
.form-field textarea:focus {
  outline: 2px solid var(--accent-soft);
  border-color: var(--accent);
}

.page__notice {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--up);
  font-size: 13px;
  background: var(--up-soft);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.page__error {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--down);
  font-size: 13px;
  background: var(--down-soft);
  border: 1px solid var(--down-border, var(--border));
  border-radius: var(--radius-sm);
}

.cell-code {
  color: var(--ink-2);
  font-family: var(--font-mono, ui-monospace, monospace);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.plan-tag {
  display: inline-flex;
  align-items: center;
  padding: 1px 8px;
  color: var(--accent);
  font-size: 12px;
  background: var(--accent-soft);
  border-radius: var(--radius-pill);
}

.link-button {
  padding: 0;
  margin-right: 8px;
  color: var(--accent);
  font-family: inherit;
  font-size: 13px;
  background: none;
  border: 0;
  cursor: pointer;
}

.link-button:hover {
  text-decoration: underline;
}

.link-button.is-danger {
  color: var(--down);
}

.primary-button {
  height: 34px;
  padding: 0 14px;
  color: var(--on-accent);
  font-family: inherit;
  font-weight: 600;
  font-size: 13px;
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.button-ghost {
  height: 34px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.tenant-form {
  display: grid;
  gap: 12px 16px;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
}

.form-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: var(--ink-3);
  font-size: 12px;
}

.form-field em {
  color: var(--down);
  font-style: normal;
}

.form-field--wide {
  grid-column: 1 / -1;
}

.form-field textarea {
  height: auto;
  min-height: 60px;
  padding: 8px 10px;
  resize: vertical;
}

.form-field input:disabled {
  background: var(--surface-2);
  opacity: 0.75;
}

.form-error {
  margin: 0;
  color: var(--down);
  font-size: 13px;
}

.form-actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}
</style>
