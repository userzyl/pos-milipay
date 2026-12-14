<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { MchStore } from '@/api/mch'

/** 门店新增/编辑表单；字段与 store 白名单一致。 */
const props = withDefaults(defineProps<{ initial?: MchStore | null; saving?: boolean }>(), {
  initial: null,
  saving: false
})
const emit = defineEmits<{
  submit: [payload: Record<string, unknown>]
  cancel: []
}>()

const initial = props.initial
const form = reactive({
  store_no: initial?.store_no ?? '',
  store_name: initial?.store_name ?? '',
  address: initial?.address ?? '',
  business_hours: initial?.business_hours ?? '',
  app_id: initial?.app_id ?? ''
})
const localError = ref('')

function onSubmit(): void {
  if (!form.store_no.trim() || !form.store_name.trim()) {
    localError.value = '门店号与名称必填'
    return
  }
  localError.value = ''
  // 通用实体接口的 Map 白名单使用 camelCase 字段名（storeNo/storeName/...）。
  emit('submit', {
    id: initial?.id,
    storeNo: form.store_no.trim(),
    storeName: form.store_name.trim(),
    address: form.address.trim(),
    businessHours: form.business_hours.trim(),
    appId: form.app_id.trim()
  })
}
</script>

<template>
  <form class="store-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="error" role="alert">{{ localError }}</p>
    <label class="field"><span>门店号</span><input v-model="form.store_no" /></label>
    <label class="field"><span>门店名称</span><input v-model="form.store_name" /></label>
    <label class="field"><span>地址</span><input v-model="form.address" /></label>
    <label class="field"><span>营业时间</span><input v-model="form.business_hours" /></label>
    <label class="field"><span>应用 ID</span><input v-model="form.app_id" /></label>
    <button type="submit" class="primary-button" :disabled="saving">保存门店</button>
    <button type="button" class="link-button" @click="emit('cancel')">取消</button>
  </form>
</template>

<style scoped>
.store-form {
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
