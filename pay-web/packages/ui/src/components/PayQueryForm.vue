<script setup lang="ts">
/**
 * 查询区基座（F12 §3.4）。
 *
 * 页面只放筛选项；查询/重置按钮与 `@submit.prevent` 由本组件统一处理，
 * 避免原生提交导致整页刷新丢状态。
 */
withDefaults(
  defineProps<{
    loading?: boolean
    submitText?: string
    resetText?: string
  }>(),
  {
    loading: false,
    submitText: '查询',
    resetText: '重置'
  }
)

const emit = defineEmits<{ search: []; reset: [] }>()
</script>

<template>
  <form class="pay-query-form" @submit.prevent="emit('search')">
    <div class="pay-query-form__fields">
      <slot />
    </div>
    <div class="pay-query-form__actions">
      <button type="submit" class="pay-query-form__submit" :disabled="loading">
        {{ submitText }}
      </button>
      <button type="button" class="pay-query-form__reset" @click="emit('reset')">
        {{ resetText }}
      </button>
    </div>
  </form>
</template>

<style scoped>
.pay-query-form {
  display: flex;
  gap: 16px;
  align-items: flex-end;
  justify-content: space-between;
  padding: 14px 16px;
  margin-bottom: 16px;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow:
    var(--shadow-1),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.3);
}

.pay-query-form__fields {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  gap: 12px 16px;
}

.pay-query-form__actions {
  display: flex;
  gap: 8px;
}

.pay-query-form__submit,
.pay-query-form__reset {
  height: 32px;
  padding: 0 16px;
  font-family: inherit;
  font-weight: 600;
  font-size: 12px;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    filter var(--dur-fast) var(--ease-out),
    transform var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.pay-query-form__submit {
  color: var(--on-accent);
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border: 1px solid transparent;
  box-shadow: 0 8px 20px var(--accent-soft);
}

.pay-query-form__submit:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.pay-query-form__submit:hover:not(:disabled) {
  filter: brightness(1.08);
  transform: translateY(-1px);
}

.pay-query-form__submit:active:not(:disabled) {
  transform: scale(0.98);
}

.pay-query-form__reset {
  color: var(--ink-2);
  background: var(--bg);
  border: 1px solid var(--border-strong);
}

.pay-query-form__reset:hover {
  color: var(--accent);
  border-color: var(--accent);
}

@media (width <= 720px) {
  .pay-query-form {
    flex-direction: column;
    align-items: stretch;
  }

  .pay-query-form__actions {
    justify-content: flex-end;
  }
}
</style>
