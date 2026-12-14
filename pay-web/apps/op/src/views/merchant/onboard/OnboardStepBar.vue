<script setup lang="ts">
import { computed } from 'vue'
import type { OnboardStep } from './onboard-steps'

/**
 * A 商务开通步骤条（需求 §5.1 A 路径）。
 *
 * 无障碍硬约束 A-01-g：步骤状态**不得只靠颜色**。这里用 `✓ / ● / ○` 三种字形
 * + 步骤序号 + `aria-current="step"` 三重编码；色块只是装饰（`aria-hidden`）。
 * 灰化截图后仍能读出"第 3 步做过、第 4 步正在做、第 5 步没做"。
 */
const props = defineProps<{
  steps: readonly OnboardStep[]
  /** 当前应推进到的步骤 key；之前的视为已完成。 */
  current: string
}>()

const currentIndex = computed(() => props.steps.findIndex((step) => step.key === props.current))

type StepState = 'done' | 'current' | 'todo'

const GLYPH: Readonly<Record<StepState, string>> = { done: '✓', current: '●', todo: '○' }

const view = computed(() =>
  props.steps.map((step, index) => {
    const state: StepState =
      index < currentIndex.value ? 'done' : index === currentIndex.value ? 'current' : 'todo'
    return { ...step, state, glyph: GLYPH[state], no: index + 1 }
  })
)
</script>

<template>
  <ol class="stepbar" aria-label="开通流程">
    <li
      v-for="step in view"
      :key="step.key"
      class="stepbar__item"
      :class="`is-${step.state}`"
      :aria-current="step.state === 'current' ? 'step' : undefined"
    >
      <span class="stepbar__glyph" aria-hidden="true">{{ step.glyph }}</span>
      <span class="stepbar__index">{{ step.no }}</span>
      <span class="stepbar__label">{{ step.label }}</span>
      <span class="stepbar__hint">{{ step.hint }}</span>
    </li>
  </ol>
</template>

<style scoped>
.stepbar {
  display: grid;
  gap: 0;
  grid-template-columns: repeat(auto-fit, minmax(168px, 1fr));
  padding: 0;
  margin: 0 0 var(--space-4);
  overflow: hidden;
  list-style: none;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.stepbar__item {
  display: grid;
  gap: 2px;
  grid-template-columns: 16px 14px minmax(0, 1fr);
  align-items: baseline;
  padding: 12px 14px;
  border-right: 1px solid var(--border);
}

.stepbar__item:last-child {
  border-right: 0;
}

.stepbar__glyph {
  color: var(--ink-4);
  font-size: 12px;
}

.stepbar__index {
  color: var(--ink-4);
  font-variant-numeric: tabular-nums;
  font-size: var(--text-label);
}

.stepbar__label {
  color: var(--ink-2);
  font-weight: 500;
  font-size: var(--text-body);
}

.stepbar__hint {
  grid-column: 1 / -1;
  margin-top: 2px;
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.5;
}

.stepbar__item.is-done .stepbar__glyph,
.stepbar__item.is-done .stepbar__label {
  color: var(--up);
}

.stepbar__item.is-current {
  background: var(--accent-soft);
}

.stepbar__item.is-current .stepbar__glyph,
.stepbar__item.is-current .stepbar__label {
  color: var(--accent);
  font-weight: 600;
}
</style>
