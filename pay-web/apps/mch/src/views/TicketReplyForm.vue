<script setup lang="ts">
import { ref } from 'vue'

/** 工单回复表单；只收集内容，提交由页面执行。 */
withDefaults(
  defineProps<{
    ticketNo: string
    saving?: boolean
  }>(),
  { saving: false }
)

const emit = defineEmits<{ submit: [content: string]; cancel: [] }>()
const content = ref('')

function onSubmit(): void {
  if (!content.value.trim()) return
  emit('submit', content.value.trim())
  content.value = ''
}
</script>

<template>
  <form class="reply-form" @submit.prevent="onSubmit">
    <label class="field">
      <span>回复工单 {{ ticketNo }}</span>
      <textarea v-model="content" rows="3" />
    </label>
    <button type="submit" class="primary-button" :disabled="saving">发送回复</button>
  </form>
</template>

<style scoped>
.reply-form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 280px;
  font-size: 13px;
}

.field textarea {
  padding: 6px 8px;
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
</style>
