<script setup lang="ts">
import { DM_STEPS, stepBlockReason, stepMark } from './dm-steps'
import type { DmStepCode, DmStepMark } from './dm-steps'

/**
 * 五步进度轨（`DmCreateWizard` 子组件）。
 *
 * 这一屏回答的是"我现在在哪、下一步是什么、跳过会怎样"。
 * 需求把"缺失后果"写成了原表的一列，说明它不是一个提示而是一个判定依据，
 * 所以每步旁边必须常驻后果文案——不能只在点"下一步"时才弹一次。
 *
 * A-01-g：步骤态用 `✓/●/○` + 序号 + `aria-current="step"` 三通道，
 * 灰度或色盲下仍可判定。
 */
const props = defineProps<{
  done: readonly DmStepCode[]
  current: number
  /** 无权限的步骤整项不出现（H4 只做减法）。 */
  allowed: readonly DmStepCode[]
}>()

function stateOf(no: number, code: DmStepCode): DmStepMark {
  if (props.done.includes(code)) return 'done'
  return no === props.current ? 'current' : 'todo'
}

function blocked(code: DmStepCode, no: number): string {
  if (no === props.current) return ''
  if (props.done.includes(code)) return ''
  return stepBlockReason(code, props.done)
}
</script>

<template>
  <ol class="rail">
    <li
      v-for="step in DM_STEPS"
      v-show="allowed.includes(step.code)"
      :key="step.code"
      :class="`is-${stateOf(step.no, step.code)}`"
      :aria-current="step.no === current ? 'step' : undefined"
    >
      <span class="rail__mark" aria-hidden="true">{{ stepMark(stateOf(step.no, step.code)) }}</span>
      <div class="rail__body">
        <p class="rail__head">
          <span class="rail__no">第 {{ step.no }} 步</span>
          <strong>{{ step.label }}</strong>
        </p>
        <p class="rail__req">必填：{{ step.requirement }}</p>
        <p class="rail__gap">
          缺失后果：<strong>{{ step.consequence }}</strong>
        </p>
        <p v-if="blocked(step.code, step.no)" class="rail__block">
          {{ blocked(step.code, step.no) }}
        </p>
      </div>
    </li>
  </ol>
</template>

<style scoped>
.rail {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 0 0 var(--space-4);
  padding: 0;
  list-style: none;
}

.rail li {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: 18px minmax(0, 1fr);
  align-items: start;
  padding: var(--space-3) var(--space-3);
  border-left: 2px solid var(--border);
}

.rail li.is-done {
  border-left-color: var(--up);
}

.rail li.is-current {
  background: var(--accent-soft);
  border-left-color: var(--accent);
}

.rail__mark {
  color: var(--ink-3);
  font-size: var(--text-label);
  text-align: center;
}

.rail li.is-done .rail__mark {
  color: var(--up);
}

.rail li.is-current .rail__mark {
  color: var(--accent);
}

.rail__head {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  margin: 0;
}

.rail__no {
  color: var(--ink-3);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.rail__head strong {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.rail__req {
  margin: 2px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.6;
}

.rail__gap {
  margin: 4px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.6;
}

.rail__gap strong {
  color: var(--warn);
  font-weight: 600;
}

.rail__block {
  margin: 6px 0 0;
  padding: 4px var(--space-2);
  color: var(--down);
  font-size: var(--text-label);
  line-height: 1.6;
  background: var(--down-soft);
  border-radius: var(--radius-sm);
}
</style>
