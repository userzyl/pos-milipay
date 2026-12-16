<script setup lang="ts">
import { computed, ref, useSlots } from 'vue'
import { DownOutlined } from '@ant-design/icons-vue'

/**
 * 筛选区（规范 §6.1）。
 *
 * 与老 `PayQueryForm` 的差别（这里是**新增**骨架，不替换既有组件）：
 *   1. **更多筛选可折叠**：默认只露关键词 + 1–2 个枚举，其余收进「更多筛选 (N)」，
 *      并在按钮上显示被收起的条件数——旧实现把 10 个字段平铺两行，密度过高；
 *   2. **已选条件 chips**：每个可点 ✕ 移除，移除后立即查询（不要求再点"查询"）；
 *   3. 查询 / 重置仍是显式动作，避免输入即请求。
 *
 * 折叠状态由页面决定是否写入 URL（`?adv=1`），本组件只发事件。
 */
export interface FilterChip {
  readonly key: string
  readonly label: string
  readonly value: string
}

const props = withDefaults(
  defineProps<{
    /** 已选条件 chips；由页面从 route.query 反推，组件不自己存。 */
    chips?: readonly FilterChip[]
    loading?: boolean
    submitText?: string
    resetText?: string
    /** 「更多筛选」默认是否展开。 */
    advancedOpen?: boolean
  }>(),
  {
    chips: () => [],
    loading: false,
    submitText: '查询',
    resetText: '重置',
    advancedOpen: false
  }
)

const emit = defineEmits<{
  search: []
  reset: []
  'remove-chip': [key: string]
  'update:advancedOpen': [value: boolean]
}>()

const slots = useSlots()
const advanced = ref(props.advancedOpen)

const hasAdvanced = computed(() => Boolean(slots.advanced))

function toggleAdvanced(): void {
  advanced.value = !advanced.value
  emit('update:advancedOpen', advanced.value)
}

function removeChip(key: string): void {
  emit('remove-chip', key)
}
</script>

<template>
  <form class="list-toolbar" @submit.prevent="emit('search')">
    <div class="list-toolbar__row">
      <div class="list-toolbar__fields">
        <slot />
      </div>

      <div class="list-toolbar__actions">
        <button
          v-if="hasAdvanced"
          type="button"
          class="list-toolbar__more"
          :aria-expanded="advanced"
          @click="toggleAdvanced"
        >
          更多筛选
          <span v-if="advanced" class="list-toolbar__more-n">已展开</span>
          <DownOutlined class="list-toolbar__more-caret" :class="{ 'is-open': advanced }" aria-hidden="true" />
        </button>
        <button type="submit" class="button" :disabled="loading" :aria-busy="loading ? 'true' : undefined">
          <span v-if="loading" class="list-toolbar__spinner" aria-hidden="true" />
          {{ submitText }}
        </button>
        <button type="button" class="button is-ghost" @click="emit('reset')">
          {{ resetText }}
        </button>
      </div>
    </div>

    <div v-if="advanced && hasAdvanced" class="list-toolbar__advanced">
      <slot name="advanced" />
    </div>

    <div v-if="chips.length > 0" class="list-toolbar__chips">
      <span class="list-toolbar__chips-label">已选</span>
      <button
        v-for="chip in chips"
        :key="chip.key"
        type="button"
        class="list-toolbar__chip"
        :aria-label="`移除筛选条件 ${chip.label}：${chip.value}`"
        @click="removeChip(chip.key)"
      >
        <span class="list-toolbar__chip-key">{{ chip.label }}</span>
        <span class="list-toolbar__chip-value">{{ chip.value }}</span>
        <span class="list-toolbar__chip-x" aria-hidden="true">✕</span>
      </button>
    </div>
  </form>
</template>

<style scoped>
/* 筛选区：L1 卡片但**无阴影**——视觉权重必须低于表格（表格才是要读的结果） */
.list-toolbar {
  padding: var(--space-3) var(--space-4);
  margin-bottom: var(--space-3);
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  transition: border-color var(--dur-fast) var(--ease-out);
}

.list-toolbar:focus-within {
  border-color: var(--border-strong);
}

.list-toolbar__row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-end;
  justify-content: space-between;
}

.list-toolbar__fields {
  display: flex;
  flex: 1 1 420px;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: flex-end;
}

/* 动作区：左侧 1px 竖分隔，用分隔线而非间距差划分区（规范 §8.5） */
.list-toolbar__actions {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  align-items: center;
  padding-left: var(--space-4);
  border-left: 1px solid var(--border);
}

.list-toolbar__more {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  height: 36px;
  padding: 0 10px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  background: transparent;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.list-toolbar__more:hover {
  color: var(--ink-1);
  background: var(--surface-2);
}

.list-toolbar__more-n {
  color: var(--accent);
  font-size: var(--text-micro);
}

.list-toolbar__more-caret {
  font-size: 9px;
  transition: transform var(--dur-fast) var(--ease-out);
}

.list-toolbar__more-caret.is-open {
  transform: rotate(180deg);
}

.list-toolbar__advanced {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: flex-end;
  padding-top: var(--space-3);
  margin-top: var(--space-3);
  border-top: 1px dashed var(--border);
  animation: list-toolbar-reveal var(--dur-base) var(--ease-out) both;
}

.list-toolbar__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  padding-top: var(--space-3);
  margin-top: var(--space-3);
  border-top: 1px solid var(--border-soft);
}

.list-toolbar__chips-label {
  color: var(--ink-3);
  font-size: var(--text-micro);
  letter-spacing: 0.04em;
}

/* chip：主色软底 + 主色字，✕ 单独一档。
 * 不用描边：描边 chip 在 5 个并排时会形成"栅格噪音" */
.list-toolbar__chip {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  height: 24px;
  padding: 0 8px;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-micro);
  background: var(--accent-soft);
  border: 0;
  border-radius: var(--radius-pill);
  cursor: pointer;
  transition:
    background-color var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out);
}

.list-toolbar__chip:hover {
  color: var(--on-accent);
  background: var(--accent);
}

.list-toolbar__chip-key {
  opacity: 0.72;
}

.list-toolbar__chip-value {
  font-weight: var(--weight-semibold);
}

.list-toolbar__chip-x {
  font-size: 9px;
  opacity: 0.66;
}

/* 加载态 spinner：保留按钮原文（A13 禁止把文字换成"加载中…"） */
.list-toolbar__spinner {
  width: 12px;
  height: 12px;
  border: 1.5px solid currentcolor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: list-toolbar-spin 800ms linear infinite;
}

@keyframes list-toolbar-spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes list-toolbar-reveal {
  from {
    opacity: 0;
    transform: translate3d(0, -4px, 0);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@media (width <= 720px) {
  .list-toolbar__row {
    flex-direction: column;
    align-items: stretch;
  }

  .list-toolbar__actions {
    padding-top: var(--space-3);
    padding-left: 0;
    border-top: 1px solid var(--border);
    border-left: 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .list-toolbar__more-caret,
  .list-toolbar__advanced,
  .list-toolbar__spinner {
    animation: none;
    transition: none;
  }
}
</style>
