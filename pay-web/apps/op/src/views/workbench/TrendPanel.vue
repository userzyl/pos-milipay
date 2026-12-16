<script setup lang="ts">
import { computed } from 'vue'
import { PayLineChart, type PayLinePoint } from '@pos-web/ui'
import type { WorkbenchTrend } from '@/api/workbench'

/**
 * 近 7 日交易趋势（工作台新增）。
 *
 * 数据由服务端聚合后整块下发；后端没给 `trend` 时整块不渲染，
 * 不用前端拼假数据（避免“图表有了但数字是编的”）。
 */
const props = defineProps<{ trend?: WorkbenchTrend }>()

const points = computed<readonly PayLinePoint[]>(() =>
  (props.trend?.points ?? []).map((point) => ({
    label: point.label,
    value: point.value,
    display: point.display
  }))
)
</script>

<template>
  <section v-if="trend" class="trend" aria-labelledby="trend-title">
    <header class="trend__head">
      <div>
        <h2 id="trend-title" class="trend__title">{{ trend.title }}</h2>
        <p class="trend__metric">{{ trend.metric }}</p>
      </div>
      <span class="trend__badge">分时</span>
    </header>

    <PayLineChart :items="points" :label="trend.title" unit="元" :height="168" />

    <p class="trend__note">只统计成功与已退款的交易；按整点小时切分，展示最近 8 小时。</p>
  </section>
</template>

<style scoped>
.trend {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
  padding: var(--space-4) var(--space-5) var(--space-4);
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

.trend__head {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
}

.trend__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-section);
}

.trend__metric {
  margin: 2px 0 0;
  color: var(--ink-3);
  font-size: var(--text-caption);
}

.trend__badge {
  flex: 0 0 auto;
  padding: 2px 8px;
  color: var(--ink-3);
  font-size: var(--text-caption);
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
}

.trend__note {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-caption);
}
</style>
