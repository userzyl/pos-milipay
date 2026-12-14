<script setup lang="ts">
import MenusPanel from './MenusPanel.vue'
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">菜单配置</h1>
        <p class="page__hint">
          平台模板定义四端菜单与治理二级；角色授权只决定"哪个角色看得到哪些菜单"，
          真正的接口权限仍由权限码校验。未授权的入口不出现，不置灰。
        </p>
      </div>
    </header>
    <MenusPanel />
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.page__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
