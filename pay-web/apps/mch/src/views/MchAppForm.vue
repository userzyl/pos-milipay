<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { MchAppRow } from '@/api/mch'

/** MCH 应用新增/编辑表单；通用实体写白名单使用 camelCase。 */
const props = withDefaults(defineProps<{ initial?: MchAppRow | null; saving?: boolean }>(), {
  initial: null,
  saving: false
})
const emit = defineEmits<{
  submit: [payload: Record<string, unknown>]
  cancel: []
}>()

const initial = props.initial
const form = reactive({
  appId: initial?.appId ?? '',
  appName: initial?.appName ?? '',
  notifyUrl: initial?.notifyUrl ?? '',
  ipWhitelist: '',
  sceneCodes: ''
})
const localError = ref('')

function onSubmit(): void {
  if (!form.appId.trim() || !form.appName.trim()) {
    localError.value = '应用 ID 与名称必填'
    return
  }
  if (form.notifyUrl.trim() && !form.notifyUrl.trim().startsWith('https://')) {
    localError.value = '回调地址必须是 HTTPS'
    return
  }
  localError.value = ''
  emit('submit', {
    id: initial?.id,
    appId: form.appId.trim(),
    appName: form.appName.trim(),
    notifyUrl: form.notifyUrl.trim(),
    ipWhitelist: form.ipWhitelist.trim(),
    sceneCodes: form.sceneCodes.trim()
  })
}
</script>

<template>
  <form class="app-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="error" role="alert">{{ localError }}</p>
    <label class="field"
      ><span>应用 ID</span><input v-model="form.appId" :disabled="Boolean(initial)"
    /></label>
    <label class="field"><span>应用名称</span><input v-model="form.appName" /></label>
    <label class="field"
      ><span>回调地址</span><input v-model="form.notifyUrl" placeholder="https://"
    /></label>
    <label class="field"
      ><span>IP 白名单</span><input v-model="form.ipWhitelist" placeholder="逗号分隔"
    /></label>
    <label class="field"
      ><span>场景编码</span><input v-model="form.sceneCodes" placeholder="逗号分隔"
    /></label>
    <button type="submit" class="primary-button" :disabled="saving">保存应用</button>
    <button type="button" class="link-button" @click="emit('cancel')">取消</button>
  </form>
</template>

<style scoped>
.app-form {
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
