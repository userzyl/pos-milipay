<script setup lang="ts">
import { reactive, ref } from 'vue'

/** 工单新建表单；只收集字段，提交由页面执行。 */
withDefaults(defineProps<{ saving?: boolean }>(), { saving: false })
const emit = defineEmits<{
  submit: [payload: { ticket_type: string; priority: string; subject: string }]
  cancel: []
}>()

const form = reactive({ ticket_type: 'CONSULT', priority: 'NORMAL', subject: '' })
const localError = ref('')

function onSubmit(): void {
  if (!form.subject.trim()) {
    localError.value = '工单主题必填'
    return
  }
  localError.value = ''
  emit('submit', {
    ticket_type: form.ticket_type,
    priority: form.priority,
    subject: form.subject.trim()
  })
}
</script>

<template>
  <form class="create-form" @submit.prevent="onSubmit">
    <p v-if="localError" class="error" role="alert">{{ localError }}</p>
    <label class="field">
      <span>类型</span>
      <select v-model="form.ticket_type">
        <option value="CONSULT">咨询</option>
        <option value="FAULT">故障</option>
        <option value="COMPLAINT">投诉</option>
      </select>
    </label>
    <label class="field">
      <span>优先级</span>
      <select v-model="form.priority">
        <option value="LOW">低</option>
        <option value="NORMAL">普通</option>
        <option value="HIGH">高</option>
      </select>
    </label>
    <label class="field"><span>主题</span><input v-model="form.subject" /></label>
    <button type="submit" class="primary-button" :disabled="saving">提交</button>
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
