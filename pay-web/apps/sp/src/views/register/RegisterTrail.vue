<script setup lang="ts">
import { computed } from 'vue'
import type { RegisterStep } from './register-steps'

/**
 * 自助开通步骤条（需求 §5.1.1 ①②③④）。
 *
 * 无障碍 A-01-g：步骤状态用 `✓ / ● / ○` 字形 + 序号 + `aria-current="step"`，
 * 不只靠颜色。灰化截图后仍能读出"前两步做过、第三步正在做、第四步没做"。
 */
const props = defineProps<{
  steps: readonly RegisterStep[]
  current: string
}>()

const currentIndex = computed(() => props.steps.findIndex((step) => step.key === props.current))

const view = computed(() =>
  props.steps.map((step, index) => {
    const state = index < currentIndex.value ? 'done' : index === currentIndex.value ? 'current' : 'todo'
    return {
      ...step,
      state,
      glyph: state === 'done' ? '✓' : state === 'current' ? '●' : '○',
      no: index + 1
    }
  })
)
</script>

<template>
  <ol class="trail" aria-label="自助开通流程">
    <li
      v-for="step in view"
      :key="step.key"
      class="trail__item"
      :class="`is-${step.state}`"
      :aria-current="step.state === 'current' ? 'step' : undefined"
    >
      <span class="trail__glyph" aria-hidden="true">{{ step.glyph }}</span>
      <span class="trail__no">{{ step.no }}</span>
      <span class="trail__label">{{ step.label }}</span>
      <span class="trail__hint">{{ step.hint }}</span>
    </li>
  </ol>
</template>

<style scoped>
.trail {
  display: grid;
  gap: 0;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  padding: 0;
  margin: 0 0 var(--space-4);
  overflow: hidden;
  list-style: none;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.trail__item {
  display: grid;
  gap: 2px;
  grid-template-columns: 16px 14px minmax(0, 1fr);
  align-items: baseline;
  padding: 12px 14px;
  border-right: 1px solid var(--border);
}

.trail__item:last-child {
  border-right: 0;
}

.trail__glyph,
.trail__no {
  color: var(--ink-4);
  font-size: 12px;
}

.trail__no {
  font-variant-numeric: tabular-nums;
  font-size: var(--text-label);
}

.trail__label {
  color: var(--ink-2);
  font-weight: 500;
  font-size: var(--text-body);
}

.trail__hint {
  grid-column: 1 / -1;
  margin-top: 2px;
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.5;
}

.trail__item.is-done .trail__glyph,
.trail__item.is-done .trail__label {
  color: var(--up);
}

.trail__item.is-current {
  background: var(--accent-soft);
}

.trail__item.is-current .trail__glyph,
.trail__item.is-current .trail__label {
  color: var(--accent);
  font-weight: 600;
}
</style>
