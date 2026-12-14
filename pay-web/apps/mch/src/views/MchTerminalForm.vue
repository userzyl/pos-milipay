<script setup lang="ts">
import { reactive, ref } from 'vue'

/** 终端新增表单；通用实体 Map 白名单使用 camelCase。 */
withDefaults(defineProps<{ saving?: boolean }>(), { saving: false })
const emit = defineEmits<{
  submit: [payload: Record<string, unknown>]
  cancel: []
}>()

const form = reactive({ terminal_no: '', store_no: '', device_type: '', sn_cipher: '' })
const localError = ref('')

function onSubmit(): void {
  if (!form.terminal_no.trim() || !form.store_no.trim()) {
    localError.value = '终端号与门店号必填'
    return
  }
  localError.value = ''
  emit('submit', {
    terminalNo: form.terminal_no.trim(),
    storeNo: form.store_no.trim(),
    deviceType: form.device_type.trim(),
    snCipher: form.sn_cipher.trim()
  })
}
</script>

<template>
  <form class="terminal-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="error" role="alert">{{ localError }}</p>
    <label class="field"><span>终端号</span><input v-model="form.terminal_no" /></label>
    <label class="field"><span>门店号</span><input v-model="form.store_no" /></label>
    <label class="field"><span>设备类型</span><input v-model="form.device_type" /></label>
    <label class="field"><span>SN</span><input v-model="form.sn_cipher" /></label>
    <button type="submit" class="primary-button" :disabled="saving">保存终端</button>
    <button type="button" class="link-button" @click="emit('cancel')">取消</button>
  </form>
</template>

<style scoped>
.terminal-form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.field input {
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
