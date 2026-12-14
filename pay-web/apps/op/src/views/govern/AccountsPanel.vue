<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { describeRequestError, formatDate } from '@pos-web/shared'
import { PayDataTable, PayQueryForm, PayStatusTag } from '@pos-web/ui'
import { fetchAccountRows, fetchRoleRows, type AccountRow, type RoleRow } from '@/api/approval-execute'
import { session } from '@/stores/instance'
import AccountCreateForm from './accounts/AccountCreateForm.vue'
import AccountRowOps from './accounts/AccountRowOps.vue'
import OneTimePassword from './accounts/OneTimePassword.vue'
import { ACCOUNT_COLUMNS, ACCOUNT_STATUS_OPTIONS, SCOPE_LABEL } from './accounts/account-options'
import { useAccountActions, accountEmptyText, filterAccounts } from './accounts/use-account-actions'

/**
 * P-OP-11 账号 CRUD（需求 §3.11、§15.1，F-14/D-01）。
 *
 * 这一页补的是**写操作**：此前账号面板纯只读，员工入职无法建号、离职无法停用与交接——
 * 而"账号不回收"是 RLS 层面最直接的安全风险。
 *
 * 四条不可让步的纪律：
 * 1. **密码只显示一次**：初始密码与重置密码都只在当次响应里出现，后端不提供查询；
 * 2. **数据域受 `scopeWithin` 约束**：非平台账号不能建 `PLATFORM` 域（等于自升权限）；
 * 3. **停用不等于交接**：停用只让人登不进去，名下资源仍挂在它身上；
 * 4. 权限只做减法：无写权限时动作区整块不渲染，不出现置灰按钮。
 *
 * 写操作编排在 `accounts/use-account-actions.ts`（五个动作共用错误处理与回读），
 * 本页只做权限裁剪、列表渲染与空态归因。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('gov.account.read')
const canCreate = auth.can('gov.account.create') && !readonly
const canEdit = auth.can('gov.account.edit') && !readonly
const canDisable = auth.can('gov.account.disable') && !readonly
const canReset = auth.can('gov.account.resetpwd') && !readonly
const canHandover = auth.can('gov.account.handover') && !readonly
const operatorScope = auth.dataScope ?? 'PLATFORM'

const rows = ref<readonly AccountRow[]>([])
const roles = ref<readonly RoleRow[]>([])
const loading = ref(true)
const listError = ref('')
const creating = ref(false)

const actions = useAccountActions(load)

/** 关键字与状态都在本地过滤：治理场景账号是小表，来回请求反而慢且会闪。 */
const view = computed(() => filterAccounts(rows.value, actions.filters))

const filteredOut = computed(() => view.value.length === 0 && rows.value.length > 0)

/** 空态要区分"筛掉了"与"真的没有"，两者的引导动作完全不同。 */
const emptyText = computed(() => accountEmptyText(view.value.length, rows.value.length))

async function load(): Promise<void> {
  loading.value = true
  listError.value = ''
  try {
    const [accountRows, roleRows] = await Promise.all([fetchAccountRows(), fetchRoleRows()])
    /*
     * **浅拷贝再赋值**，不要直接把响应数组塞进 ref。
     *
     * 原因：ref 赋值时 Vue 用 `hasChanged()` 比较新旧值，同一引用即视为"没变"，
     * 不触发重渲染。fixtures 的 `/accounts` 由模块级数组派生，
     * 建号后数组被 push 了新元素，但引用未变；API 层已做映射，
     * 这里再浅拷贝一次，界面就不会停在旧快照。
     * 真实后端每次返回新 JSON 不会踩到，但页面不该依赖这一点。
     */
    rows.value = [...accountRows]
    roles.value = [...roleRows]
  } catch (caught) {
    listError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

function scopeLabel(scope: string): string {
  return SCOPE_LABEL[scope] ?? scope
}

function asRow(value: unknown): AccountRow {
  return value as AccountRow
}

async function onCreate(payload: Parameters<typeof actions.create>[0]): Promise<void> {
  const ok = await actions.create(payload)
  if (ok) creating.value = false
}

onMounted(() => {
  if (canPage) void load()
})
</script>

<template>
  <section class="panel">
    <header class="panel__head">
      <div>
        <h2 class="panel__title">账号</h2>
        <p class="panel__hint">
          账号是权限的载体：<strong>建号要限数据域，离职要停用+交接</strong>。
          停用只让人登不进去，名下资源不会自动转移。
        </p>
      </div>
      <button v-if="canCreate" type="button" class="btn-primary" @click="creating = !creating">
        {{ creating ? '收起新建' : '新建账号' }}
      </button>
    </header>
    <p class="panel__scope">
      你当前的数据域是「{{ scopeLabel(operatorScope) }}」，新建账号时只能授予该域内的角色与数据域；平台域选项仅平台账号可见。
    </p>

    <OneTimePassword
      v-if="actions.oneTime.value"
      :scene="actions.oneTime.value.scene"
      :account-label="actions.oneTime.value.label"
      :password="actions.oneTime.value.password"
      :note="actions.oneTime.value.note"
      @close="actions.oneTime.value = null"
    />
    <section v-if="creating && canCreate" class="create-block">
      <h3 class="create-block__title">新建账号</h3>
      <AccountCreateForm
        :operator-scope="operatorScope"
        :roles="roles"
        :busy="actions.busy.value"
        :readonly="readonly"
        @submit="onCreate"
        @cancel="creating = false"
      />
    </section>

    <PayQueryForm :loading="loading" @search="load" @reset="actions.clearFilters">
      <label class="field">
        <span>关键字</span>
        <input v-model="actions.filters.keyword" placeholder="登录名 / 姓名 / 账号号" />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="actions.filters.status">
          <option v-for="item in ACCOUNT_STATUS_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="actions.actionError.value" class="err" role="alert">
      {{ actions.actionError.value }}
    </p>
    <p v-if="actions.notice.value" class="info" role="status">{{ actions.notice.value }}</p>

    <PayDataTable
      :columns="ACCOUNT_COLUMNS"
      :rows="view"
      row-key="account_no"
      :state="!canPage ? 'forbidden' : listError ? 'error' : 'ready'"
      :loading="loading"
      :error-text="listError"
      :empty-scene="filteredOut ? 'filtered' : 'firstUse'"
      :empty-text="emptyText"
      :total="view.length"
      @retry="load"
    >
      <template #bodyCell="{ column, record }">
        <PayStatusTag
          v-if="column.key === 'status'"
          kind="account"
          :code="String(record.status ?? '')"
        />
        <span v-else-if="column.key === 'data_scope'" class="cell-scope">
          {{ scopeLabel(String(record.data_scope ?? '')) }}
        </span>
        <span v-else-if="column.key === 'created_at'" class="cell-time">
          {{ formatDate(String(record.created_at ?? '')) }}
        </span>
        <span v-else>{{ record[column.key] ?? '—' }}</span>
      </template>

      <template #actions="{ record }">
        <AccountRowOps
          :record="asRow(record)"
          :accounts="rows"
          :roles="roles"
          :can-edit="canEdit"
          :can-disable="canDisable"
          :can-reset="canReset"
          :can-handover="canHandover"
          :readonly="readonly"
          @update="actions.update(record, $event)"
          @disable="actions.disable(record, $event)"
          @reset="actions.resetPassword(record)"
          @handover="actions.handover(record, $event)"
        />
      </template>
    </PayDataTable>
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
  margin-bottom: var(--space-2);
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

.panel__hint strong {
  color: var(--ink-2);
}

.panel__scope {
  padding: 8px 12px;
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.create-block {
  padding: 14px 16px;
  margin-bottom: var(--space-3);
  background: var(--panel-2);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
}

.create-block__title {
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.btn-primary {
  flex: 0 0 auto;
  height: 32px;
  padding: 0 16px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.err,
.info {
  padding: 8px 12px;
  margin: 0 0 12px;
  font-size: var(--text-body);
  line-height: 1.7;
  border: 1px solid;
  border-radius: var(--radius-sm);
}

.err {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}

.info {
  color: var(--info);
  background: var(--info-soft);
  border-color: var(--info-border);
}

.cell-scope {
  color: var(--ink-2);
}

.cell-time {
  color: var(--ink-2);
  font-variant-numeric: tabular-nums;
}
</style>
