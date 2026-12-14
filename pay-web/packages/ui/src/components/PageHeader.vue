<script setup lang="ts">
/**
 * 页头（展示组件，不含业务逻辑）。
 *
 * 统一「标题 + 说明 + 右侧动作」的三段式页头；渐变竖条是四端共用的品牌信号。
 * 样式定义在 global.css 的 `.page-header`，保证未使用本组件的旧页面结构一致。
 */
withDefaults(
  defineProps<{
    title: string
    description?: string
  }>(),
  {
    description: ''
  }
)
</script>

<template>
  <header class="page-header">
    <div class="page-header__heading">
      <h1 class="page-header__title">{{ title }}</h1>
      <p v-if="description" class="page-header__desc">{{ description }}</p>
      <slot name="meta" />
    </div>
    <div v-if="$slots.actions || $slots.default" class="page-header__actions">
      <slot />
      <slot name="actions" />
    </div>
  </header>
</template>
