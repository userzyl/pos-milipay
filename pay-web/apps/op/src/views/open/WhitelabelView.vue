<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, dictOptions } from '@pos-web/shared'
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
  fetchWhitelabels,
  saveWhitelabel,
  setWhitelabelStatus,
  verifyWhitelabel,
  WHITELABEL_DOMAIN_TYPES,
  type WhitelabelView
} from '@/api/whitelabel'
import { useListFilter } from '@/composables/useListFilter'

/**
 * 白标与域名（开放平台 → 白标与域名）。
 *
 * ## 为什么"验证 TXT 记录"必须是流程的核心
 *
 * 谁都能填一个域名。只验证"域名能访问到平台"是不够的 ——
 * 那只能证明域名指向了这里，不能证明域名是申请者的。
 * 如果谁都能填，任何人都能把别人的域名指向自己的收银台（钓鱼的经典做法）。
 *
 * 所以流程是：填域名 → 平台给一条 TXT 记录 → 域名所有者在 DNS 里加这条 TXT →
 * 平台读到才算通过。**未通过验证的域名不能启用。**
 *
 * ## 为什么 Logo 要 https
 *
 * 收银台页面是 https 的，mixed content 会被浏览器直接拦掉，
 * 所以 Logo 填 http 地址等于"买家看不到 Logo"。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('open.whitelabel.read')
const canWrite = auth.can('open.whitelabel.write') && !readonly

const rows = ref<readonly WhitelabelView[]>([])
const loading = ref(false)
const listError = ref('')
const actionError = ref('')
const notice = ref('')

const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter(
  rows,
  {
    searchable: (row) => [row.domain, row.brand_title],
    statusOf: (row) => row.status,
    statusOptions: ['PENDING', 'ACTIVE', 'FAILED', 'DISABLED']
  }
)

const columns: readonly PayTableColumn[] = [
  { key: 'domain', title: '域名', dataIndex: 'domain', width: 220 },
  { key: 'domain_type', title: '类型', dataIndex: 'domain_type', width: 130 },
  { key: 'brand_title', title: '品牌标题', dataIndex: 'brand_title', width: 170 },
  { key: 'cert_expire_at', title: '证书到期', dataIndex: 'cert_expire_at', width: 120 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 110 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 190 }
]

const typeLabel = (value: string): string =>
  WHITELABEL_DOMAIN_TYPES.find((item) => item.value === value)?.label ?? value

const statusOptions = computed(() => dictOptions('whitelabelStatus'))

/* ── 新增/编辑弹窗 ─────────────────────────────────────────────── */
const formOpen = ref(false)
const editingDomain = ref<string | null>(null)
const saving = ref(false)
const formError = ref('')
const form = reactive({
  domain: '',
  domain_type: 'CASHIER',
  cert_expire_at: '',
  brand_title: '',
  logo_url: ''
})

/* ── TXT 验证提示弹窗 ──────────────────────────────────────────── */
const verifyTarget = ref<WhitelabelView | null>(null)

const formTitle = computed(() => (editingDomain.value ? '编辑白标域名' : '新增白标域名'))

/** 证书是否已过期（给红字提示，不阻断）。 */
const certExpired = computed(() => {
  if (!form.cert_expire_at) return false
  const t = Date.parse(form.cert_expire_at)
  return Number.isFinite(t) && t < Date.now()
})

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  listError.value = ''
  try {
    rows.value = await fetchWhitelabels({})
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
  editingDomain.value = null
  form.domain = ''
  form.domain_type = 'CASHIER'
  form.cert_expire_at = ''
  form.brand_title = ''
  form.logo_url = ''
  formError.value = ''
  formOpen.value = true
}

function openEdit(row: WhitelabelView): void {
  editingDomain.value = row.domain
  form.domain = row.domain
  form.domain_type = row.domain_type
  form.cert_expire_at = row.cert_expire_at
  form.brand_title = row.brand_title
  form.logo_url = row.logo_url
  formError.value = ''
  formOpen.value = true
}

async function submit(): Promise<void> {
  formError.value = ''
  const domain = form.domain.trim().toLowerCase()
  if (!domain) {
    formError.value = '域名必填。'
    return
  }
  if (/^https?:\/\//i.test(domain)) {
    formError.value = '域名不要带 http(s):// 前缀，只填主机名（如 pay.example.com）。'
    return
  }
  if (form.logo_url && !/^https:\/\//.test(form.logo_url.trim())) {
    formError.value = 'Logo 地址必须以 https:// 开头：收银台是 https 页面，混合内容会被浏览器拦。'
    return
  }
  if (form.cert_expire_at && !/^\d{4}-\d{2}-\d{2}$/.test(form.cert_expire_at)) {
    formError.value = '证书到期时间格式应为 YYYY-MM-DD。'
    return
  }

  saving.value = true
  try {
    const saved = await saveWhitelabel(
      {
        domain,
        domain_type: form.domain_type,
        cert_expire_at: form.cert_expire_at.trim(),
        brand_title: form.brand_title.trim(),
        logo_url: form.logo_url.trim()
      },
      createIdempotencyKey()
    )
    notice.value =
      saved.status === 'PENDING'
        ? `「${saved.domain}」已登记，当前为「待验证」：请在 DNS 里添加 TXT 记录后点「验证」。`
        : `「${saved.domain}」已保存。`
    formOpen.value = false
    await load()
  } catch (caught) {
    formError.value = describeRequestError(caught)
  } finally {
    saving.value = false
  }
}

/** 打开验证弹窗：把要填的 TXT 记录名与值摆出来，运营才能去 DNS 加。 */
function openVerify(row: WhitelabelView): void {
  verifyTarget.value = row
}

async function doVerify(): Promise<void> {
  const target = verifyTarget.value
  if (!target) return
  actionError.value = ''
  saving.value = true
  try {
    await verifyWhitelabel(target.domain, createIdempotencyKey())
    notice.value = `「${target.domain}」TXT 记录校验通过，白标已启用。`
    verifyTarget.value = null
    await load()
  } catch (caught) {
    // 验证失败时把原因原样带出来（含 TXT 记录名与值，方便对照）
    actionError.value = describeRequestError(caught)
  } finally {
    saving.value = false
  }
}

async function toggle(row: WhitelabelView): Promise<void> {
  actionError.value = ''
  const next = row.status !== 'ACTIVE'
  try {
    await setWhitelabelStatus(row.domain, next, createIdempotencyKey())
    notice.value = `「${row.domain}」已${next ? '启用' : '停用'}。`
    await load()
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
    title="白标与域名"
    description="让商户和服务商用自有域名访问收银台与门户。域名归属必须通过文本记录验证，只有域名所有人完成验证后才能启用。"
  >
    <template #actions>
      <button v-if="canWrite" type="button" class="button" @click="openCreate">新增域名</button>
    </template>

    <p v-if="!canRead" class="page__info" role="status">
      当前账号没有白标读取权限（open.whitelabel.read），入口不显示。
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
            placeholder="域名 / 品牌标题"
            aria-label="按域名或品牌标题搜索"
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

      <p v-if="filteredOut" class="page__info">当前没有匹配的域名。可以清空关键字或放宽状态条件。</p>

      <PayDataTable
      :searchable="false"
        :columns="columns"
        :rows="visibleRows"
        row-key="domain"
        :loading="loading"
        :error-text="listError"
        :state="listError ? 'error' : loading ? 'loading' : 'ready'"
        empty-text="还没有白标域名。点右上角「新增域名」开始配置。"
        @retry="load"
      >
        <template #bodyCell="{ column, record, text }">
          <template v-if="column.key === 'domain_type'">
            {{ typeLabel(String(record.domain_type ?? '')) }}
          </template>
          <template v-else-if="column.key === 'status'">
            <PayStatusTag dict="whitelabelStatus" :code="String(record.status ?? '')" />
          </template>
          <template v-else>{{ text }}</template>
        </template>

        <template #actions="{ record }">
          <template v-if="canWrite">
            <button
              v-if="record.status === 'PENDING' || record.status === 'FAILED'"
              type="button"
              class="link-button"
              @click="openVerify(record as unknown as WhitelabelView)"
            >
              验证
            </button>
            <button
              type="button"
              class="link-button"
              @click="openEdit(record as unknown as WhitelabelView)"
            >
              编辑
            </button>
            <button
              v-if="record.status === 'ACTIVE' || record.status === 'DISABLED'"
              type="button"
              class="link-button"
              @click="toggle(record as unknown as WhitelabelView)"
            >
              {{ record.status === 'ACTIVE' ? '停用' : '启用' }}
            </button>
          </template>
        </template>
      </PayDataTable>
    </template>

    <!-- 新增/编辑 -->
    <PayModal :open="formOpen" :title="formTitle" width="md" @close="formOpen = false">
      <form class="wl-form" @submit.prevent="submit">
        <label class="wl-form__field">
          <span>域名</span>
          <input
            v-model="form.domain"
            :readonly="Boolean(editingDomain)"
            placeholder="pay.example.com（不要带 http://）"
          />
          <small>只填主机名。域名归属要靠文本记录验证来证明。</small>
        </label>

        <label class="wl-form__field">
          <span>用途</span>
          <select v-model="form.domain_type">
            <option v-for="item in WHITELABEL_DOMAIN_TYPES" :key="item.value" :value="item.value">
              {{ item.label }} · {{ item.hint }}
            </option>
          </select>
        </label>

        <label class="wl-form__field">
          <span>品牌标题</span>
          <input v-model="form.brand_title" placeholder="如：示例支付收银台" />
          <small>显示在收银台顶部，代替平台默认品牌。</small>
        </label>

        <label class="wl-form__field">
          <span>Logo 地址</span>
          <input v-model="form.logo_url" placeholder="https://cdn.example.com/logo.png" />
          <small>必须 https：收银台是 https 页面，混合内容会被浏览器拦掉。</small>
        </label>

        <label class="wl-form__field">
          <span>证书到期时间</span>
          <input v-model="form.cert_expire_at" placeholder="2027-03-15（YYYY-MM-DD）" />
          <small v-if="certExpired" class="wl-form__warn">
            证书已过期：请更换证书，否则顾客访问会看到浏览器安全警告。
          </small>
        </label>

        <p v-if="formError" class="wl-form__error" role="alert">{{ formError }}</p>

        <div class="wl-form__actions">
          <button type="button" class="btn" @click="formOpen = false">取消</button>
          <button type="submit" class="btn btn--primary" :disabled="saving || !canWrite">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </PayModal>

    <!-- TXT 验证 -->
    <PayModal
      :open="verifyTarget !== null"
      :title="`验证域名归属 · ${verifyTarget?.domain ?? ''}`"
      width="md"
      @close="verifyTarget = null"
    >
      <div v-if="verifyTarget" class="wl-verify">
        <p class="wl-verify__lead">
          请让域名所有人把下面这条 <strong>TXT 记录</strong> 加到 DNS 里，然后点「开始验证」。
        </p>
        <dl class="wl-verify__records">
          <div>
            <dt>记录类型</dt>
            <dd>TXT</dd>
          </div>
          <div>
            <dt>主机记录</dt>
            <dd><code>{{ verifyTarget.txt_record_name }}</code></dd>
          </div>
          <div>
            <dt>记录值</dt>
            <dd><code>{{ verifyTarget.txt_record_value }}</code></dd>
          </div>
        </dl>
        <p class="wl-verify__hint">
          为什么要验证：只验证"域名能访问平台"是不够的 —— 那只能证明域名指向了这里，
          不能证明域名是申请者的。有了 TXT 记录，才算证明确实是域名所有人在配置。
        </p>
        <div class="wl-form__actions">
          <button type="button" class="btn" @click="verifyTarget = null">稍后再验</button>
          <button type="button" class="btn btn--primary" :disabled="saving" @click="doVerify">
            {{ saving ? '校验中…' : '开始验证' }}
          </button>
        </div>
      </div>
    </PayModal>
  </CrudPage>
</template>

<style scoped>
.wl-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.wl-form__field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}

.wl-form__field input,
.wl-form__field select {
  padding: 6px 8px;
  border: 1px solid var(--line-1);
  border-radius: var(--radius-sm);
}

.wl-form__field small {
  color: var(--ink-4);
  font-size: 11px;
}

.wl-form__warn {
  color: var(--error-ink, var(--ink-1));
}

.wl-form__error {
  margin: 0;
  color: var(--error-ink, var(--ink-1));
  font-size: 12px;
}

.wl-form__actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}

.wl-verify__lead {
  margin: 0 0 12px;
  font-size: 13px;
}

.wl-verify__records {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  margin: 0 0 12px;
  background: var(--surface-2);
  border-radius: var(--radius-sm);
}

.wl-verify__records div {
  display: grid;
  gap: 8px;
  grid-template-columns: 90px minmax(0, 1fr);
}

.wl-verify__records dt {
  color: var(--ink-3);
  font-size: 12px;
}

.wl-verify__records dd {
  margin: 0;
  font-size: 13px;
}

.wl-verify__records code {
  font-family: ui-monospace, monospace;
}

.wl-verify__hint {
  margin: 0 0 12px;
  color: var(--ink-3);
  font-size: 12px;
}

.btn--primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
