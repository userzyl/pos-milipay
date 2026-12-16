<script setup lang="ts">
import { reactive, ref } from 'vue'
import { statusLabel } from '@pos-web/shared'

/** 员工新增表单；不收集密码，角色仅合法 roleCode。 */
withDefaults(defineProps<{ saving?: boolean }>(), { saving: false })
const emit = defineEmits<{
  submit: [payload: { login_name: string; role_code: string }]
  cancel: []
}>()

const form = reactive({ login_name: '', role_code: 'MCH_ADMIN' })
const localError = ref('')
const ROLE_OPTIONS = ['MCH_ADMIN']

function onSubmit(): void {
  if (!form.login_name.trim()) {
    localError.value = '登录名必填'
    return
  }
  localError.value = ''
  emit('submit', { login_name: form.login_name.trim(), role_code: form.role_code })
}
</script>

<template>
  <form class="create-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="error" role="alert">{{ localError }}</p>
    <label class="field"><span>登录名</span><input v-model="form.login_name" /></label>
    <label class="field">
      <span>角色</span>
      <select v-model="form.role_code">
        <option v-for="item in ROLE_OPTIONS" :key="item" :value="item">{{ statusLabel('roleCode', item) }}</option>
      </select>
    </label>
    <button type="submit" class="primary-button" :disabled="saving">创建</button>
    <button type="button" class="link-button" @click="emit('cancel')">取消</button>
  </form>
</template>

<style scoped>
.create-form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.field input,
.field select {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.primary-button {
  padding: 6px 16px;
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.link-button {
  padding: 0;
  color: var(--pay-color-primary);
  background: none;
  border: 0;
  cursor: pointer;
}

.error {
  flex-basis: 100%;
  margin: 0;
  color: var(--pay-color-danger);
}
</style>
