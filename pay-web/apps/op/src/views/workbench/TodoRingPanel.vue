<script setup lang="ts">
import { computed } from 'vue'
import { PayRing, type PayRingSegment } from '@pos-web/ui'
import type { WorkbenchTodo } from '@/api/workbench'
import { session } from '@/stores/instance'

/**
 * 待办分布环形（工作台第二排可视化）。
 *
 * 与「我的待办」共用同一条权限裁剪规则（H4）：无权查看的类别整项不出现，
 * 不能在环形图里露出数量，否则等于绕过页面做权限泄漏。
 * 分段的 value 直接取服务端下发的 count；占比由 PayRing 统一换算。
 */
const props = defineProps<{ todos: readonly WorkbenchTodo[] }>()

const auth = session().auth
const TONES = ['up', 'warn', 'neutral', 'down'] as const

const visible = computed(() => props.todos.filter((item) => auth.can(item.permission)))
const active = computed(() => visible.value.filter((item) => item.count > 0))
const total = computed(() => active.value.reduce((sum, item) => sum + item.count, 0))
const hiddenCount = computed(() => props.todos.length - visible.value.length)

const segments = computed<readonly PayRingSegment[]>(() =>
  active.value.map((item, index) => ({
    label: item.label,
    value: item.count,
    tone: TONES[index % TONES.length]
  }))
)
</script>

<template>
  <section class="todo-ring" aria-labelledby="workbench-todo-ring-title">
    <header class="todo-ring__head">
      <h2 id="workbench-todo-ring-title" class="todo-ring__title">待办分布</h2>
      <span v-if="total > 0" class="todo-ring__note tabular">共 {{ total }} 项</span>
    </header>

    <PayRing
      :segments="segments"
      label="待办分布"
      unit="项"
      :size="116"
      empty-text="当前权限范围内暂无待办"
    />

    <p v-if="hiddenCount > 0" class="todo-ring__foot">
      另有 {{ hiddenCount }} 类待办不在你的权限范围内，因此不显示。
    </p>
  </section>
</template>

<style scoped>
.todo-ring {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
  padding: var(--space-4) var(--space-5);
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

.todo-ring__head {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  justify-content: space-between;
}

.todo-ring__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-section);
}

.todo-ring__note {
  color: var(--ink-3);
  font-size: var(--text-caption);
}

.todo-ring__foot {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-caption);
  line-height: 1.6;
}
</style>
