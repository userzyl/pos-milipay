<script setup lang="ts">
import { reactive, ref } from 'vue'

/** 直连应用创建表单；密钥不在此收集。 */
withDefaults(defineProps<{ saving?: boolean }>(), { saving: false })
const emit = defineEmits<{
  submit: [
    payload: {
      app_id: string
      app_name: string
      notify_url: string
      scene_codes: string
      ip_whitelist: string
    }
  ]
  cancel: []
}>()

const form = reactive({
  app_id: '',
  app_name: '',
  notify_url: '',
  scene_codes: '',
  ip_whitelist: ''
})
const localError = ref('')

function onSubmit(): void {
  if (!form.app_id.trim() || !form.app_name.trim()) {
    localError.value = '应用 ID 与名称必填'
    return
  }
  if (!form.notify_url.trim().startsWith('https://')) {
    localError.value = '回调地址必须是 HTTPS'
    return
  }
  if (!form.ip_whitelist.trim()) {
    localError.value = 'IP 白名单为空即拒绝'
    return
  }
  localError.value = ''
  emit('submit', {
    app_id: form.app_id.trim(),
    app_name: form.app_name.trim(),
    notify_url: form.notify_url.trim(),
    scene_codes: form.scene_codes.trim(),
    ip_whitelist: form.ip_whitelist.trim()
  })
}
</script>

<template>
  <form class="app-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="error" role="alert">{{ localError }}</p>
    <label class="field"><span>应用 ID</span><input v-model="form.app_id" /></label>
    <label class="field"><span>应用名称</span><input v-model="form.app_name" /></label>
    <label class="field"
      ><span>回调地址</span><input v-model="form.notify_url" placeholder="https://"
    /></label>
    <label class="field"
      ><span>场景编码</span><input v-model="form.scene_codes" placeholder="逗号分隔"
    /></label>
    <label class="field"
      ><span>IP 白名单</span><input v-model="form.ip_whitelist" placeholder="逗号分隔，空即拒绝"
    /></label>
    <button type="submit" class="primary-button" :disabled="saving">创建应用</button>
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
