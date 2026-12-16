<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, displayValue, statusLabel } from '@pos-web/shared'
import {DictText, PayDataTable, PayDrawer, PayQueryForm, PayStatusTag   } from '@pos-web/ui'
import {
  createRole,
  disableRole,
  enableRole,
  fetchPublishedPermissions,
  fetchRoleRows,
  fetchRoleVersions,
  roleEditable,
  updateRole,
  type RoleRow,
  type RoleVersionRow
} from '@/api/approval-execute'
import {
  fetchMenuTree,
  fetchRoleMenuCodes,
  saveRoleMenuCodes,
  type MenuNode
} from '@/api/menu-config'
import { fetchRoleDataScope, saveRoleDataScope } from '@/api/org'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'
import RoleRowOps from './roles/RoleRowOps.vue'
import { ROLE_COLUMNS, SCOPE_LABEL, roleEmptyText } from './roles/role-columns'

/**
 * P-OP-11 角色面板：§3.9 租户自建角色写操作。
 *
 * 四条边界在页面上明示：只从平台白名单勾选、必须是管理员角色子集、不含平台专属码、
 * 不可删除只停用；停用前必须迁移持有账号（后端 count 校验，页面展示原因）。
 */
const auth = session().auth
const canPage = auth.can('gov.role.read')
const canCreate = auth.can('gov.role.create')
const canEdit = auth.can('gov.role.edit')
const canDisable = auth.can('gov.role.disable')
const canVersion = auth.can('gov.role.version')
const canMenuRead = auth.can('sys.menu.read')
const canMenuRoleRead = auth.can('sys.menu.roleread')
const canGrant = auth.can('sys.menu.grant') && auth.readonly !== true
const canScopeRead = auth.can('sys.role.datascoperead')
const canScopeWrite = auth.can('sys.role.datascope') && auth.readonly !== true

const rows = ref<readonly RoleRow[]>([])

/**
 * 列表筛选（关键字）。
 *
 * 角色接口全量返回，筛选在页面内做。只给关键字不给状态下拉 ——
 * 角色的「状态」是启用/停用，但筛选价值低（角色数量少，全部可见更直观），
 * 少一个下拉比多一个没人用的下拉好。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter<RoleRow>(
  rows,
  { searchable: (row) => [row.role_code, row.role_name] }
)

const loading = ref(true)
const listError = ref('')
const actionError = ref('')
const whitelist = ref<readonly string[]>([])
const versions = ref<readonly RoleVersionRow[]>([])
const showForm = ref(false)
const editing = ref<RoleRow | null>(null)
const form = reactive({ role_code: '', role_name: '', remark: '', perm_codes: [] as string[] })

const tenantId = ref(auth.identity?.tenantId ?? '0')
const authOpen = ref(false)
const authRole = ref<RoleRow | null>(null)
const authMenuTree = ref<readonly MenuNode[]>([])
const authMenuAll = ref<readonly string[]>([])
const authChecked = ref<string[]>([])
const authScope = ref('')
const authBusy = ref(false)
const authLoading = ref(false)
const authError = ref('')
const authNotice = ref('')

const SCOPE_OPTIONS = ['PLATFORM', 'SERVICE_PROVIDER', 'MERCHANT', 'DIRECT_MERCHANT', 'SELF', 'DEPT']

interface FlatMenu {
  readonly node: MenuNode
  readonly depth: number
}
function flattenMenu(nodes: readonly MenuNode[], depth = 0, out: FlatMenu[] = []): FlatMenu[] {
  for (const node of nodes) {
    out.push({ node, depth })
    flattenMenu(node.children, depth + 1, out)
  }
  return out
}
const authMenus = computed(() => flattenMenu(authMenuTree.value))
const authMenuCodes = computed(() => new Set(authMenus.value.map((item) => item.node.menu_code)))

const builtinCount = computed(() => rows.value.filter((row) => row.builtin).length)
const emptyText = computed(() => roleEmptyText(builtinCount.value))

async function load(): Promise<void> {
  loading.value = true
  listError.value = ''
  try {
    rows.value = [...(await fetchRoleRows())]
    if (canCreate || canEdit) whitelist.value = [...(await fetchPublishedPermissions())]
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  form.role_code = ''
  form.role_name = ''
  form.remark = ''
  form.perm_codes = []
  actionError.value = ''
  showForm.value = true
}

function openEdit(row: RoleRow): void {
  const editable = roleEditable(row)
  if (!editable.editable) {
    actionError.value = editable.reason
    return
  }
  editing.value = row
  form.role_code = row.role_code
  form.role_name = row.role_name
  form.remark = ''
  form.perm_codes = []
  actionError.value = ''
  showForm.value = true
}

async function submit(): Promise<void> {
  actionError.value = ''
  if (!form.role_code.trim() || !form.role_name.trim() || form.perm_codes.length === 0) {
    actionError.value = '角色编码、名称与至少一个权限点必填'
    return
  }
  try {
    const payload = {
      role_code: form.role_code.trim(),
      role_name: form.role_name.trim(),
      remark: form.remark.trim() || undefined,
      perm_codes: form.perm_codes
    }
    if (editing.value) {
      await updateRole(payload, `role-update-${Date.now()}`)
    } else {
      await createRole(payload, `role-create-${Date.now()}`)
    }
    showForm.value = false
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function toggleStatus(row: RoleRow): Promise<void> {
  actionError.value = ''
  try {
    if (row.status === 'ACTIVE') {
      await disableRole(row.role_code, `role-disable-${Date.now()}`)
    } else {
      await enableRole(row.role_code, `role-enable-${Date.now()}`)
    }
    await load()
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function loadVersions(row: RoleRow): Promise<void> {
  actionError.value = ''
  try {
    versions.value = [...(await fetchRoleVersions(row.role_code))]
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  }
}

async function openAuth(row: RoleRow): Promise<void> {
  authRole.value = row
  authOpen.value = true
  authError.value = ''
  authNotice.value = ''
  authLoading.value = true
  authMenuTree.value = []
  authMenuAll.value = []
  authChecked.value = []
  authScope.value = ''
  try {
    if (canMenuRead) {
      authMenuTree.value = await fetchMenuTree('op')
    }
    if (canMenuRoleRead) {
      const codes = await fetchRoleMenuCodes(row.role_code, tenantId.value.trim() || '0')
      authMenuAll.value = codes
      authChecked.value = codes.filter((code) => authMenuCodes.value.has(code))
    }
    if (canScopeRead) {
      const scope = await fetchRoleDataScope(tenantId.value.trim() || '0', row.role_code)
      authScope.value = scope.scope_type ?? ''
    }
  } catch (caught) {
    authError.value = describeRequestError(caught)
  } finally {
    authLoading.value = false
  }
}

/** 勾选联动：勾子带父，取消父清子；与服务端"完整 menu_codes"口径一致。 */
function toggleAuthMenu(code: string): void {
  const parentOf = new Map<string, string | null>()
  const childrenOf = new Map<string, string[]>()
  for (const item of authMenus.value) {
    parentOf.set(item.node.menu_code, item.node.parent_code ?? null)
    const list = childrenOf.get(item.node.menu_code) ?? []
    for (const child of item.node.children) list.push(child.menu_code)
    childrenOf.set(item.node.menu_code, list)
  }
  const next = new Set(authChecked.value)
  if (next.has(code)) {
    next.delete(code)
    const stack = [...(childrenOf.get(code) ?? [])]
    while (stack.length > 0) {
      const child = stack.pop()
      if (!child) continue
      next.delete(child)
      stack.push(...(childrenOf.get(child) ?? []))
    }
  } else {
    next.add(code)
    let cursor = parentOf.get(code) ?? null
    while (cursor) {
      next.add(cursor)
      cursor = parentOf.get(cursor) ?? null
    }
  }
  authChecked.value = [...next]
}

/** 半选：父节点自身未勾、但有后代被勾。原生 checkbox 的 indeterminate 只接受属性绑定。 */
function isPartial(code: string): boolean {
  if (authChecked.value.includes(code)) return false
  const node = authMenus.value.find((item) => item.node.menu_code === code)?.node
  if (!node) return false
  const stack = [...node.children]
  while (stack.length > 0) {
    const child = stack.pop()
    if (!child) continue
    if (authChecked.value.includes(child.menu_code)) return true
    stack.push(...child.children)
  }
  return false
}

async function saveAuth(): Promise<void> {
  if (!authRole.value) return
  authBusy.value = true
  authError.value = ''
  authNotice.value = ''
  try {
    if (canGrant) {
      const otherEnds = authMenuAll.value.filter((code) => !authMenuCodes.value.has(code))
      const merged = [...otherEnds, ...authChecked.value]
      await saveRoleMenuCodes(
        authRole.value.role_code,
        merged,
        createIdempotencyKey(),
        tenantId.value.trim() || '0'
      )
      authMenuAll.value = merged
    }
    if (canScopeWrite && authScope.value) {
      await saveRoleDataScope(
        tenantId.value.trim() || '0',
        authRole.value.role_code,
        authScope.value,
        createIdempotencyKey()
      )
    }
    authNotice.value = '授权已保存；已登录会话在下一次令牌刷新时生效（降权/停用立即生效）'
  } catch (caught) {
    authError.value = describeRequestError(caught)
  } finally {
    authBusy.value = false
  }
}

onMounted(() => {
  if (canPage) void load()
})
</script>

<template>
  <section class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">角色</h2>
        <p class="panel__hint">
          租户自建角色只能从平台已发布权限点勾选，且必须是<strong>管理员角色子集</strong>，
          不得包含渠道配置、成本、路由、密钥重置等平台专属权限；<strong>不可删除，只能停用</strong>。
        </p>
      </div>
      <button v-if="canCreate" type="button" class="panel__btn" @click="openCreate">
        新建角色
      </button>
    </header>

    <p v-if="actionError" class="warn" role="alert">{{ actionError }}</p>

    
    <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="角色编码或名称"
          aria-label="按角色编码或名称搜索"
        />
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="page__info">当前没有匹配的角色。可以清空关键字重试。</p>
    <PayDataTable
      :searchable="false"
      :columns="ROLE_COLUMNS"
      :rows="visibleRows"
      row-key="role_code"
      :state="!canPage ? 'forbidden' : listError ? 'error' : 'ready'"
      :loading="loading"
      :error-text="listError"
      :empty-scene="builtinCount > 0 ? 'noData' : 'firstUse'"
      :empty-text="emptyText"
      :total="rows.length"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <span v-if="column.key === 'role_code'" class="cell-code">
          <span class="cell-code__name">{{ statusLabel('roleCode', String(record.role_code)) }}</span>
          <code class="cell-code__raw">{{ record.role_code }}</code>
        </span>
        <span
          v-else-if="column.key === 'kind'"
          :class="record.builtin ? 'tag-builtin' : 'tag-custom'"
        >
          {{ record.builtin ? '内置' : '自定义' }}
        </span>
        <span v-else-if="column.key === 'data_scope'" class="cell-scope">
          {{ SCOPE_LABEL[String(record.data_scope ?? '')] ?? '未知数据域' }}
        </span>
        <span v-else-if="column.key === 'permission_count'" class="cell-num">
          {{ record.permission_count }} 项
        </span>
        <span v-else-if="column.key === 'account_count'" class="cell-num">
          {{ record.account_count }} 个
        </span>
                <PayStatusTag
          v-else-if="column.key === 'channel_status'"
          dict="channelStatus"
          :code="String(record['channel_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'source_status'"
          dict="sourceStatus"
          :code="String(record['source_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'diff_status'"
          dict="reconDiffStatus"
          :code="String(record['diff_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'approval_status'"
          dict="approvalStatus"
          :code="String(record['approval_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'job_status'"
          dict="jobRunStatus"
          :code="String(record['job_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'run_status'"
          dict="jobRunStatus"
          :code="String(record['run_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'tenant_status'"
          dict="tenantStage"
          :code="String(record['tenant_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'state'"
          dict="enableStatus"
          :code="String(record['state'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'pay_status'"
          kind="payment"
          :code="String(record['pay_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'payment_status'"
          kind="payment"
          :code="String(record['payment_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'refund_status'"
          kind="refund"
          :code="String(record['refund_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'settle_status'"
          kind="settlement"
          :code="String(record['settle_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'settlement_status'"
          kind="settlement"
          :code="String(record['settlement_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'payout_status'"
          kind="payout"
          :code="String(record['payout_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'split_status'"
          kind="split"
          :code="String(record['split_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'invoice_status'"
          kind="invoice"
          :code="String(record['invoice_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'deposit_status'"
          kind="deposit"
          :code="String(record['deposit_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'applyment_status'"
          kind="applyment"
          :code="String(record['applyment_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'account_status'"
          kind="account"
          :code="String(record['account_status'] ?? '')"
        />
        <PayStatusTag
          v-else-if="column.key === 'role_code'"
          dict="roleCode"
          :code="String(record['role_code'] ?? '')"
        />
                <DictText
          v-else-if="column.key === 'channel_type'"
          kind="channelType"
          :code="record['channel_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'access_mode'"
          kind="accessMode"
          :code="record['access_mode'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'settle_mode'"
          kind="settleMode"
          :code="record['settle_mode'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'scene_code'"
          kind="sceneCode"
          :code="record['scene_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'capability_code'"
          kind="sceneCode"
          :code="record['capability_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'category_code'"
          kind="merchantCategory"
          :code="record['category_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'parent_code'"
          kind="parentCategory"
          :code="record['parent_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'platform_status'"
          kind="statusMapResult"
          :code="record['platform_status'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'entry_mode'"
          kind="entryMode"
          :code="record['entry_mode'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'risk_level'"
          kind="riskLevel"
          :code="record['risk_level'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'merchant_type'"
          kind="orgType"
          :code="record['merchant_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'pool_type'"
          kind="abnormalPoolType"
          :code="record['pool_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'decision'"
          kind="routeDecision"
          :code="record['decision'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'diff_type'"
          kind="reconDiffType"
          :code="record['diff_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'account_type'"
          kind="accountType"
          :code="record['account_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'tier'"
          kind="planTier"
          :code="record['tier'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'tenant_type'"
          kind="tenantType"
          :code="record['tenant_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'plan_no'"
          kind="saasPlan"
          :code="record['plan_no'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'webhook_status'"
          kind="appHealth"
          :code="record['webhook_status'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'app_status'"
          kind="enableStatus"
          :code="record['app_status'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'job_code'"
          kind="jobCode"
          :code="record['job_code'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'exclusive_duty'"
          kind="exclusiveDuty"
          :code="record['exclusive_duty'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'report_type'"
          kind="reportType"
          :code="record['report_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'biz_type'"
          kind="approvalBiz"
          :code="record['biz_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'approval_type'"
          kind="approvalType"
          :code="record['approval_type'] as string | null | undefined"
        />
        <DictText
          v-else-if="column.key === 'hold_target'"
          kind="orgType"
          :code="record['hold_target'] as string | null | undefined"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
      </template>

      <template #actions="{ record }">
        <button
          v-if="canEdit && !record.builtin"
          type="button"
          class="link"
          @click="openEdit(record as unknown as RoleRow)"
        >
          编辑
        </button>
        <button
          v-if="canDisable && !record.builtin"
          type="button"
          class="link"
          @click="toggleStatus(record as unknown as RoleRow)"
        >
          {{ record.status === 'ACTIVE' ? '停用' : '启用' }}
        </button>
        <button
          v-if="canVersion && !record.builtin"
          type="button"
          class="link"
          @click="loadVersions(record as unknown as RoleRow)"
        >
          版本
        </button>
        <button
          v-if="canMenuRoleRead || canScopeRead"
          type="button"
          class="link"
          @click="openAuth(record as unknown as RoleRow)"
        >
          菜单与数据范围
        </button>
        <RoleRowOps :record="record as unknown as RoleRow" />
      </template>
    </PayDataTable>

    <section v-if="versions.length > 0" class="versions">
      <h3>版本历史</h3>
      <ul>
        <li v-for="item in versions" :key="item.version_no">
          v{{ item.version_no }} · 改动人 {{ item.operator }} · 影响 {{ item.affected_accounts }} 个账号 ·
          改后 {{ item.after.length }} 项
        </li>
      </ul>
    </section>

    <PayDrawer
      :open="authOpen"
      :title="authRole ? `角色授权 ${authRole.role_code}` : '角色授权'"
      subtitle="菜单/按钮授权必须是你权限的子集；数据范围只能收窄不能放宽"
      width="lg"
      @close="authOpen = false"
    >
      <p v-if="authLoading" class="hint">正在加载授权…</p>
      <p v-if="authError" class="warn" role="alert">{{ authError }}</p>
      <p v-if="authNotice" class="notice" role="status">{{ authNotice }}</p>

      <section v-if="canScopeRead" class="scope-block">
        <label class="scope-field">
          角色数据范围
          <select v-model="authScope" :disabled="!canScopeWrite">
            <option value="">（未设置）</option>
            <option v-for="scope in SCOPE_OPTIONS" :key="scope" :value="scope">
              {{ SCOPE_LABEL[scope] ?? scope }}
            </option>
          </select>
        </label>
        <p class="hint">角色数据范围是账号数据域的上界；账号只能在其内收窄。</p>
      </section>

      <section v-if="canMenuRead" class="menu-block">
        <h4 class="menu-block__title">菜单与按钮授权</h4>
        <div class="menu-list">
          <label v-for="item in authMenus" :key="item.node.menu_code" class="menu-row">
            <input
              type="checkbox"
              :checked="authChecked.includes(item.node.menu_code)"
              :indeterminate="isPartial(item.node.menu_code)"
              :disabled="!canGrant || item.node.status !== 'ACTIVE'"
              @change="toggleAuthMenu(item.node.menu_code)"
            />
            <span :style="{ paddingLeft: `${item.depth * 14}px` }">
              {{ item.node.title }}
              <span class="menu-code">{{ item.node.menu_code }}</span>
              <span class="tag">{{ item.node.menu_type }}</span>
              <span v-if="item.node.permission_code" class="menu-code">
                {{ item.node.permission_code }}
              </span>
            </span>
          </label>
          <p v-if="authMenus.length === 0" class="hint">平台模板没有该端菜单；请先在「菜单配置」建立。</p>
        </div>
        <p v-if="!canGrant" class="hint">当前账号无菜单授权写权限（sys.menu.grant），仅可查看。</p>
      </section>

      <template #footer>
        <button
          type="button"
          class="panel__btn"
          :disabled="authBusy || (!canGrant && !canScopeWrite)"
          @click="saveAuth"
        >
          {{ authBusy ? '保存中…' : '保存授权' }}
        </button>
        <button type="button" class="link" @click="authOpen = false">关闭</button>
      </template>
    </PayDrawer>

    <PayDrawer
      :open="showForm"
      :title="editing ? '编辑角色' : '新建角色'"
      width="md"
      @close="showForm = false"
    >
      <div class="modal__panel role-form">
        <label>角色编码<input v-model="form.role_code" :disabled="!!editing" /></label>
        <label>角色名称<input v-model="form.role_name" /></label>
        <label>用途说明<input v-model="form.remark" /></label>
        <fieldset>
          <legend>权限点（平台白名单）</legend>
          <label v-for="code in whitelist" :key="code" class="check">
            <input v-model="form.perm_codes" type="checkbox" :value="code" />
            {{ code }}
          </label>
        </fieldset>
        <div class="modal__actions">
          <button type="button" class="panel__btn" @click="submit">保存</button>
          <button type="button" class="link" @click="showForm = false">取消</button>
        </div>
      </div>
    </PayDrawer>
  </section>
</template>

<style scoped>
.panel {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--radius-md);
}

.panel__head {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.panel__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.panel__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.panel__btn {
  height: 32px;
  padding: 0 12px;
  color: #fff;
  background: var(--accent);
  border: 0;
  border-radius: 8px;
  cursor: pointer;
}

.warn {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--warn);
  font-size: var(--text-body);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.link {
  margin-right: 8px;
  color: var(--accent);
  background: none;
  border: 0;
  cursor: pointer;
}

.cell-code,
.cell-scope,
.cell-num {
  color: var(--ink-2);
  font-variant-numeric: tabular-nums;
}

.tag-builtin,
.tag-custom {
  display: inline-block;
  padding: 0 8px;
  font-size: var(--text-label);
  line-height: 22px;
  border-radius: var(--radius-pill);
}

.tag-builtin {
  color: var(--ink-3);
  background: var(--panel-3);
}

.tag-custom {
  color: var(--accent);
  background: var(--accent-soft);
}

.versions ul {
  padding-left: 18px;
  color: var(--ink-2);
  font-size: 12px;
}

.hint {
  margin: 0 0 8px;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.notice {
  padding: 8px 12px;
  margin: 0 0 12px;
  color: var(--info);
  font-size: var(--text-body);
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  border-radius: var(--radius-sm);
}

.scope-block,
.menu-block {
  padding: 12px;
  margin-bottom: 12px;
  background: var(--glass);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.scope-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-width: 320px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.scope-field select {
  height: 32px;
  padding: 0 8px;
  color: var(--ink-1);
  background: var(--glass-strong);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.menu-block__title {
  margin: 0 0 8px;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.menu-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 360px;
  overflow: auto;
}

.menu-row {
  display: flex;
  gap: 6px;
  align-items: center;
  color: var(--ink-2);
  font-size: var(--text-label);
}

.menu-code {
  color: var(--ink-4);
  font-family: var(--font-mono);
  font-size: var(--text-label-sm);
}

.modal {
  position: fixed;
  inset: 0;
  z-index: 40;
  display: grid;
  place-items: center;
  background: rgb(6 17 31 / 55%);
}

.modal__panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: min(520px, 92vw);
  max-height: 80vh;
  padding: 20px;
  overflow: auto;
  background: var(--bg);
  border-radius: 12px;
}

.modal__panel label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}

.modal__panel label.check {
  flex-direction: row;
  align-items: center;
  gap: 6px;
}

.modal__panel input {
  height: 32px;
  padding: 0 8px;
  font: inherit;
  border: 1px solid var(--border-strong);
  border-radius: 8px;
}

.modal__actions {
  display: flex;
  gap: 12px;
  align-items: center;
}
.cell-code {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.cell-code__name {
  color: var(--ink-1);
  font-weight: var(--weight-medium);
}

.cell-code__raw {
  color: var(--ink-4);
  font-family: var(--font-mono, ui-monospace, monospace);
  font-size: 11px;
}

.role-form {
  width: auto;
  max-width: none;
  max-height: none;
  padding: 0;
  overflow: visible;
  background: transparent;
}
</style>
