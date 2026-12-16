<script setup lang="ts">
import { computed, reactive, watch } from 'vue'
import type { AccountRow, RoleRow } from '@/api/approval-execute'
import { SCOPE_LABEL } from './account-options'

/**
 * 账号行内动作：编辑 / 停用 / 重置密码 / 交接（需求 §3.11、F-14）。
 *
 * 拆成子组件不是因为行数，而是因为这四个动作**各自的入口条件不同**，
 * 混在表格模板里最容易写错：
 * - 编辑：任何账号（停用的也能改，便于复职前先改对资料）；
 * - 停用：仅 `ACTIVE`；已停用的不显示「停用」，避免点了没反应；
 * - 重置密码：任何账号，但**停用的账号重置无意义**（登不进去），故不显示；
 * - 交接：仅 `ACTIVE`，且需要另一个目标账号可选。
 *
 * 权限只做减法（H4）：无写权限时整个动作区不渲染，不出现置灰按钮。
 */
const props = defineProps<{
  record: AccountRow
  accounts: readonly AccountRow[]
  roles: readonly RoleRow[]
  /** 写权限：`gov.account.edit` / `disable` / `resetpwd` / `handover` 任一即可显示动作区。 */
  canEdit: boolean
  canDisable: boolean
  canReset: boolean
  canHandover: boolean
  readonly: boolean
}>()

const emit = defineEmits<{
  update: [payload: { account_no: string; real_name: string; role_code: string }]
  disable: [reason: string]
  reset: []
  handover: [payload: { to_account_no: string; reason: string }]
}>()

const mode = reactive<{ kind: '' | 'edit' | 'disable' | 'handover' }>({ kind: '' })
const editForm = reactive({ real_name: '', role_code: '' })
const reason = reactive({ disable: '', handover: '' })
const targetNo = reactive({ value: '' })

const isActive = computed(() => props.record.status === 'ACTIVE')
const anyAction = computed(
  () => props.canEdit || props.canDisable || props.canReset || props.canHandover
)

/** 交接目标：排除自己与已停用的账号（转给一个登不进去的号等于资源失联）。 */
const handoverTargets = computed(() =>
  props.accounts.filter((row) => row.account_no !== props.record.account_no && row.status === 'ACTIVE')
)

const canDisableSubmit = computed(() => reason.disable.trim().length >= 2)
const canHandoverSubmit = computed(
  () => targetNo.value.length > 0 && reason.handover.trim().length >= 2
)

watch(
  () => props.record.account_no,
  () => {
    mode.kind = ''
    reason.disable = ''
    reason.handover = ''
    targetNo.value = ''
  }
)

function open(next: 'edit' | 'disable' | 'handover'): void {
  if (mode.kind === next) {
    mode.kind = ''
    return
  }
  mode.kind = next
  if (next === 'edit') {
    editForm.real_name = props.record.real_name
    editForm.role_code = props.record.role_code
  }
}

function submitEdit(): void {
  if (!editForm.real_name.trim()) return
  emit('update', {
    account_no: props.record.account_no,
    real_name: editForm.real_name.trim(),
    role_code: editForm.role_code
  })
  mode.kind = ''
}

function submitDisable(): void {
  if (!canDisableSubmit.value) return
  emit('disable', reason.disable.trim())
  mode.kind = ''
}

function submitHandover(): void {
  if (!canHandoverSubmit.value) return
  emit('handover', { to_account_no: targetNo.value, reason: reason.handover.trim() })
  mode.kind = ''
}

function roleName(code: string): string {
  return props.roles.find((row) => row.role_code === code)?.role_name ?? code
}
</script>

<template>
  <div class="row-ops">
    <div v-if="anyAction" class="row-ops__bar">
      <button v-if="canEdit && !readonly" type="button" class="link" @click="open('edit')">
        {{ mode.kind === 'edit' ? '收起' : '编辑' }}
      </button>
      <button
        v-if="canDisable && !readonly && isActive"
        type="button"
        class="link is-danger"
        @click="open('disable')"
      >
        {{ mode.kind === 'disable' ? '收起' : '停用' }}
      </button>
      <button v-if="canReset && !readonly && isActive" type="button" class="link" @click="emit('reset')">
        重置密码
      </button>
      <button
        v-if="canHandover && !readonly && isActive"
        type="button"
        class="link"
        @click="open('handover')"
      >
        {{ mode.kind === 'handover' ? '收起' : '交接' }}
      </button>
    </div>

    <PayModal
      :open="mode.kind !== ''"
      :title="mode.kind === 'edit' ? '编辑账号' : mode.kind === 'disable' ? '停用账号' : '账号交接'"
      width="sm"
      @close="mode.kind = ''"
    >
      <form v-if="mode.kind === 'edit'" class="row-ops__form" @submit.prevent="submitEdit">
        <label class="field">
          <span>姓名</span>
          <input v-model="editForm.real_name" />
        </label>
        <label class="field">
          <span>角色</span>
          <select v-model="editForm.role_code">
            <option v-for="role in roles" :key="role.role_code" :value="role.role_code">
              {{ role.role_name }}
            </option>
          </select>
        </label>
        <button type="submit" class="mini is-primary" :disabled="!editForm.real_name.trim()">
          保存
        </button>
        <p class="row-ops__hint">手机号不在此修改：换号需走本人验证，避免管理员改号后接管账号。</p>
      </form>
  
      <form v-else-if="mode.kind === 'disable'" class="row-ops__form" @submit.prevent="submitDisable">
        <label class="field is-wide">
          <span>停用原因 *（至少 2 个字）</span>
          <input v-model="reason.disable" placeholder="如：离职 / 岗位调整 / 安全事件" />
        </label>
        <button type="submit" class="mini is-danger" :disabled="!canDisableSubmit">确认停用</button>
        <p class="row-ops__hint">
          停用后名下资源<strong>不会自动转移</strong>，需另做「交接」；否则资源会挂在一个登不进去的账号上。
        </p>
      </form>
  
      <form v-else-if="mode.kind === 'handover'" class="row-ops__form" @submit.prevent="submitHandover">
        <label class="field">
          <span>交接给 *</span>
          <select v-model="targetNo.value">
            <option value="">请选择</option>
            <option v-for="row in handoverTargets" :key="row.account_no" :value="row.account_no">
              {{ row.real_name }}（{{ row.login_name }}）
            </option>
          </select>
        </label>
        <label class="field">
          <span>原因 *（至少 2 个字）</span>
          <input v-model="reason.handover" placeholder="如：离职交接" />
        </label>
        <button type="submit" class="mini is-primary" :disabled="!canHandoverSubmit">确认交接</button>
        <p class="row-ops__hint">
          交接后原账号<strong>随即停用</strong>，名下资源转给目标账号；交接记录入审计。
          目标只能是正常状态的账号，且不能是自己。
        </p>
      </form>
  
      <span v-if="anyAction && !readonly" class="row-ops__role">
        当前角色：{{ roleName(record.role_code) }} · 数据域 {{ SCOPE_LABEL[record.data_scope] ?? '未知数据域' }}
      </span>
  
      <template #footer>
        <button type="button" class="mini" @click="mode.kind = ''">取消</button>
      </template>
    </PayModal>
  </div>
</template>

<style scoped>
.row-ops {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.row-ops__bar {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
  align-items: baseline;
}

.link {
  padding: 0;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: none;
  border: 0;
  cursor: pointer;
}

.link.is-danger {
  color: var(--down);
}

.row-ops__form {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: flex-end;
  padding: 10px;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.row-ops__form .field {
  min-width: 140px;
}

.row-ops__form .is-wide {
  flex: 1 1 220px;
}

.row-ops__hint {
  flex: 1 1 100%;
  margin: 0;
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.55;
}

.row-ops__hint strong {
  color: var(--warn);
}

.row-ops__role {
  color: var(--ink-4);
  font-size: 11px;
}

.mini {
  height: 28px;
  padding: 0 12px;
  font-family: inherit;
  font-size: var(--text-label);
  border: 1px solid;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.mini.is-primary {
  color: var(--on-accent);
  background: var(--accent);
  border-color: var(--accent);
}

.mini.is-danger {
  color: var(--down);
  background: var(--bg);
  border-color: var(--down-border);
}

.mini:disabled {
  color: var(--ink-4);
  background: var(--panel-3);
  border-color: var(--border);
  cursor: not-allowed;
}
</style>
