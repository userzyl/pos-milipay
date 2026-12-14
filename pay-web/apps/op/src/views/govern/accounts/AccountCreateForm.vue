<script setup lang="ts">
import { computed, reactive } from 'vue'
import { DATA_SCOPE_OPTIONS } from './account-options'
import type { RoleRow } from '@/api/approval-execute'

/**
 * 新建账号表单（需求 §3.11、F-14/D-01）。
 *
 * 核心是**数据域受 `scopeWithin` 约束**：非平台账号不能选 `PLATFORM`。
 * 这不是"填错会被拒"，而是**选项根本不渲染**——服务商给自家人建一个
 * `PLATFORM` 域的账号，等于自升平台管理员，而这在界面上只表现为
 * "数据域"多选了一项，没人会意识到它的后果。
 */
const props = defineProps<{
  /** 操作者自身数据域，决定可选范围。 */
  operatorScope: string
  roles: readonly RoleRow[]
  busy: boolean
  readonly: boolean
}>()

const emit = defineEmits<{
  submit: [
    payload: {
      login_name: string
      real_name: string
      mobile: string
      subject_no: string
      role_code: string
      data_scope: string
    }
  ]
  cancel: []
}>()

const form = reactive({
  login_name: '',
  real_name: '',
  mobile: '',
  subject_no: '',
  role_code: '',
  data_scope: ''
})

/**
 * 与 `api/approval-execute.ts` 的 `scopeWithin` **同一规则**。
 *
 * 为什么在这里重算一次而不是只靠提交时校验：`scopeWithin` 判的是"提交的
 * payload 合不合规"，界面若不提前裁掉选项，用户会先选 `PLATFORM`、
 * 填完六个字段、点提交，才被告知不行。两条并用：界面裁选项，接口做最终拦截。
 */
function within(target: string): boolean {
  if (props.operatorScope === 'PLATFORM') return true
  return target === props.operatorScope
}

const scopeChoices = computed(() => DATA_SCOPE_OPTIONS.filter((item) => within(item.value)))

/** 只列出「能在本域内使用」的角色：跨域角色挂上来同样会造成权限错配。 */
const roleChoices = computed(() => props.roles.filter((role) => within(role.data_scope)))

const canSubmit = computed(
  () =>
    form.login_name.trim().length > 0 &&
    form.real_name.trim().length > 0 &&
    /^1[3-9]\d{9}$/.test(form.mobile.trim()) &&
    form.role_code.length > 0 &&
    form.data_scope.length > 0
)

/** 选中角色后带出该角色的数据域，避免"角色是服务商域、账号是平台域"的矛盾组合。 */
function onRoleChange(event: Event): void {
  const code = (event.target as HTMLSelectElement).value
  form.role_code = code
  const role = props.roles.find((item) => item.role_code === code)
  if (role && within(role.data_scope)) form.data_scope = role.data_scope
}

function submit(): void {
  if (!canSubmit.value) return
  emit('submit', {
    login_name: form.login_name.trim(),
    real_name: form.real_name.trim(),
    mobile: form.mobile.trim(),
    subject_no: form.subject_no.trim(),
    role_code: form.role_code,
    data_scope: form.data_scope
  })
}
</script>

<template>
  <form class="acc-form" @submit.prevent="submit">
    <p class="acc-form__note">
      数据域决定这个账号能看到谁的数据。
      <strong v-if="operatorScope !== 'PLATFORM'">
        你当前是「{{ operatorScope }}」域，只能创建本域账号——平台域选项不会出现。
      </strong>
      <strong v-else>你是平台账号，可创建任意数据域的账号。</strong>
    </p>

    <div class="acc-form__grid">
      <label class="field">
        <span>登录名 *</span>
        <input v-model="form.login_name" placeholder="全局唯一，建议 name.role" autocomplete="off" />
      </label>
      <label class="field">
        <span>姓名 *</span>
        <input v-model="form.real_name" placeholder="真实姓名" autocomplete="off" />
      </label>
      <label class="field">
        <span>手机号 *</span>
        <input v-model="form.mobile" placeholder="11 位手机号" autocomplete="off" />
      </label>
      <label class="field">
        <span>所属主体</span>
        <input v-model="form.subject_no" placeholder="如 SP20260001 / PLATFORM" autocomplete="off" />
      </label>
      <label class="field">
        <span>角色 *</span>
        <select :value="form.role_code" @change="onRoleChange">
          <option value="">请选择</option>
          <option v-for="role in roleChoices" :key="role.role_code" :value="role.role_code">
            {{ role.role_name }}（{{ role.role_code }}）
          </option>
        </select>
      </label>
      <label class="field">
        <span>数据域 *</span>
        <select v-model="form.data_scope">
          <option value="">请选择</option>
          <option v-for="item in scopeChoices" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>
    </div>

    <div class="acc-form__actions">
      <button type="submit" class="acc-form__primary" :disabled="!canSubmit || busy || readonly">
        {{ busy ? '创建中' : '创建账号并生成初始密码' }}
      </button>
      <button type="button" class="acc-form__ghost" @click="emit('cancel')">取消</button>
      <span class="acc-form__hint">
        创建后系统生成一次性初始密码，<strong>只显示一次</strong>，需当面转交。
      </span>
    </div>
  </form>
</template>

<style scoped>
.acc-form__note {
  padding: 10px 12px;
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.acc-form__note strong {
  color: var(--ink-1);
}

.acc-form__grid {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
}

.acc-form__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-4);
}

.acc-form__primary {
  height: 34px;
  padding: 0 18px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.acc-form__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.acc-form__ghost {
  height: 34px;
  padding: 0 16px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.acc-form__hint {
  flex: 1 1 240px;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.6;
}

.acc-form__hint strong {
  color: var(--warn);
}
</style>
