<script setup lang="ts">
/**
 * 404 页面（P3-03）。
 *
 * 权限不足与资源不存在共用同一形态，避免暴露资源存在性（F11 §4.4）。
 */
withDefaults(
  defineProps<{
    title?: string
    description?: string
    requestId?: string
  }>(),
  {
    title: '页面不存在',
    description: '请检查地址是否正确，或返回工作台重新进入。',
    requestId: ''
  }
)
</script>

<template>
  <section class="pay-error-page">
    <div class="pay-error-page__inner">
      <p class="pay-error-page__code" aria-hidden="true">404</p>
      <h1 class="pay-error-page__title">{{ title }}</h1>
      <p class="pay-error-page__description">{{ description }}</p>
      <p v-if="requestId" class="pay-error-page__request-id">request_id：{{ requestId }}</p>
    </div>
  </section>
</template>

<style scoped>
.pay-error-page {
  display: flex;
  min-height: 60vh;
  align-items: center;
  justify-content: center;
  padding: 48px 24px;
}

.pay-error-page__inner {
  max-width: 440px;
  padding: 40px 36px;
  text-align: center;
  background: var(--glass-bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow:
    var(--glass-shadow),
    inset 0 1px 0 var(--glass-border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.3);
}

.pay-error-page__code {
  margin: 0;
  color: var(--ink-3);
  font-weight: 700;
  font-size: 56px;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.04em;
  line-height: 1;
  opacity: 0.55;
}

.pay-error-page__title {
  margin: 16px 0 8px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: 18px;
}

.pay-error-page__description {
  margin: 0;
  color: var(--ink-3);
  font-size: 13px;
  line-height: 1.7;
}

.pay-error-page__request-id {
  margin: 14px 0 0;
  color: var(--ink-3);
  font-family: var(--font-mono);
  font-size: 12px;
  word-break: break-all;
}
</style>
