<script setup lang="ts">
import { computed, reactive } from 'vue'
import { DATA_SCOPE_OPTIONS, PERMISSION_GROUPS } from '../accounts/account-options'
import type { RoleRow } from '@/api/approval-execute'

/**
 * 角色新建/编辑表单（需求 §3.11、§15.1，F-14）。
 *
 * 两件事决定了这个表单的形态：
 * 1. **权限点只能勾选，不能手输**。手输等于让人拼权限码，拼错时角色会静默少一项能力，
 *    而界面上看不出任何异常——直到某天有人发现"这个角色就是改不了费率"。
 * 2. **角色编码创建后不可改**。它被账号、审计、数据域配置引用；
 *    改名会让历史审计里的角色与现在的角色对不上。
 *
 * 内置角色的编辑入口不在这里拦——那是列表层的判定（`roleEditable`），
 * 表单只需要保证"被调用时一定是可编辑的"。
 */
const props = defineProps<{
  /** 传入即编辑模式；不传为新建。 */
  role?: RoleRow | null
  busy: boolean
  readonly: boolean
}>()

const emit = defineEmits<{
  submit: [
    payload: {
      role_code: string
      role_name: string
      data_scope: string
      permissions: readonly string[]
    }
  ]
  cancel: []
}>()

const isEdit = computed(() => Boolean(props.role))

const form = reactive({
  role_code: props.role?.role_code ?? '',
  role_name: props.role?.role_name ?? '',
  data_scope: props.role?.data_scope ?? 'PLATFORM',
  permissions: [] as string[]
})

const canSubmit = computed(
  () => form.role_code.trim().length > 0 && form.role_name.trim().length > 0
)

function has(code: string): boolean {
  return form.permissions.includes(code)
}

function toggle(code: string): void {
  form.permissions = has(code)
    ? form.permissions.filter((item) => item !== code)
    : [...form.permissions, code]
}

const selectedCount = computed(() => form.permissions.length)

function submit(): void {
  if (!canSubmit.value) return
  emit('submit', {
    role_code: form.role_code.trim(),
    role_name: form.role_name.trim(),
    data_scope: form.data_scope,
    permissions: form.permissions
  })
}
</script>

<template>
  <form class="role-form" @submit.prevent="submit">
    <div class="role-form__grid">
      <label class="field">
        <span>角色编码 *</span>
        <input
          v-model="form.role_code"
          :disabled="isEdit"
          placeholder="如 R_SP_OPS，创建后不可修改"
        />
      </label>
      <label class="field">
        <span>角色名称 *</span>
        <input v-model="form.role_name" placeholder="如 服务商运营" />
      </label>
      <label class="field">
        <span>数据域 *</span>
        <select v-model="form.data_scope" :disabled="isEdit">
          <option v-for="item in DATA_SCOPE_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>
    </div>

    <p v-if="isEdit" class="role-form__locked">
      角色编码与数据域<strong>创建后不可修改</strong>：它们被账号、审计记录与数据域配置引用，
      改名会让历史审计里的角色与现在的角色对不上。如需不同数据域，请新建角色。
    </p>

    <fieldset class="role-form__perms">
      <legend class="role-form__legend">
        权限点 <span class="role-form__count">已选 {{ selectedCount }} 项</span>
      </legend>
      <p class="role-form__hint">
        权限点只能勾选，不提供手输——手拼权限码时拼错只会让角色静默少一项能力，界面上看不出异常。
      </p>
      <div v-for="group in PERMISSION_GROUPS" :key="group.key" class="role-form__group">
        <p class="role-form__group-title">{{ group.label }}</p>
        <div class="role-form__codes">
          <label v-for="code in group.codes" :key="code" class="role-form__code">
            <input
              type="checkbox"
              :checked="has(code)"
              :disabled="readonly"
              @change="toggle(code)"
            />
            <span>{{ code }}</span>
          </label>
        </div>
      </div>
    </fieldset>

    <div class="role-form__actions">
      <button type="submit" class="role-form__primary" :disabled="!canSubmit || busy || readonly">
        {{ busy ? '保存中' : isEdit ? '保存修改' : '创建角色' }}
      </button>
      <button type="button" class="role-form__ghost" @click="emit('cancel')">取消</button>
    </div>
  </form>
</template>

<style scoped>
.role-form__grid {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
}

.role-form__locked {
  padding: 8px 12px;
  margin: var(--space-3) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.role-form__locked strong {
  color: var(--ink-2);
}

.role-form__perms {
  padding: 12px 14px;
  margin: var(--space-3) 0 0;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.role-form__legend {
  padding: 0 6px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.role-form__count {
  color: var(--ink-3);
  font-weight: 400;
  font-size: var(--text-label);
}

.role-form__hint {
  margin: 0 0 var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.6;
}

.role-form__group + .role-form__group {
  margin-top: var(--space-2);
}

.role-form__group-title {
  margin: 0 0 4px;
  color: var(--ink-2);
  font-weight: 500;
  font-size: var(--text-label);
}

.role-form__codes {
  display: grid;
  gap: 4px 12px;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
}

.role-form__code {
  display: flex;
  gap: 6px;
  align-items: center;
  color: var(--ink-2);
  font-size: var(--text-label);
  cursor: pointer;
}

.role-form__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-3);
}

.role-form__primary {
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

.role-form__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.role-form__ghost {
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
</style>
