<script setup lang="ts">
/**
 * 页面占位（懒加载兜底）。
 *
 * P3-05 冻结的 43 页已全部接线；本组件只在注册表新增页、尚未来得及落地时兜底。
 * 形态按"说明态"处理：告诉使用者这页在哪、为什么空、下一步找谁，而不是一片空白。
 */
defineProps<{
  pageId: string
  title: string
}>()
</script>

<template>
  <section class="page-placeholder">
    <div class="page-placeholder__head">
      <span class="page-placeholder__badge" aria-hidden="true">待接入</span>
      <h1 class="page-placeholder__title">{{ title }}</h1>
    </div>
    <p class="page-placeholder__meta">页面编号 {{ pageId }}</p>
    <p class="page-placeholder__hint">
      该页已在页面注册表中登记，但当前版本还没有对应接口或页面实现。功能开放前不会出现在菜单里。
    </p>
  </section>
</template>

<style scoped>
.page-placeholder {
  padding: 28px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.page-placeholder__head {
  display: flex;
  gap: 12px;
  align-items: center;
}

.page-placeholder__badge {
  padding: 0 8px;
  color: var(--ink-3);
  font-size: 12px;
  line-height: 22px;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.page-placeholder__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-title);
  letter-spacing: -0.01em;
}

.page-placeholder__meta {
  margin: 12px 0 8px;
  color: var(--ink-3);
  font-family: var(--font-mono);
  font-size: 12px;
}

.page-placeholder__hint {
  max-width: 60ch;
  margin: 0;
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.7;
}
</style>
