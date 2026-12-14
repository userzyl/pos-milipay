<script setup lang="ts">
import { computed } from 'vue'
import { PAY_EMPTY_SCENARIO_TEXT } from '@pos-web/ui'
import type { WorkbenchTodo } from '@/api/workbench'
import { session } from '@/stores/instance'

/**
 * 我的待办（H4：权限只做减法，无权限项**不出现**，不是置灰）。
 *
 * 与 `visibleMenuSections` 同一套 checker —— 菜单里看不到的，待办里也不该看到，
 * 否则会做出"点了报 403"的入口，直接违反 H4。
 */
const props = defineProps<{
  todos: readonly WorkbenchTodo[]
  readonly?: boolean
}>()

const emit = defineEmits<{ open: [path: string] }>()

const auth = session().auth

/** 无权限项整条过滤掉；只读会话下也保留（待办是"去看"，不是"去改"）。 */
const visible = computed(() => props.todos.filter((item) => auth.can(item.permission)))

/** 只显示有量的（0 条不占位置），但若全为 0 则给正向空态（E-04，不给动作）。 */
const active = computed(() => visible.value.filter((item) => item.count > 0))
const total = computed(() => active.value.reduce((sum, item) => sum + item.count, 0))

const hiddenCount = computed(() => props.todos.length - visible.value.length)
</script>

<template>
  <section class="todo" aria-labelledby="workbench-todo-title">
    <header class="todo__head">
      <h2 id="workbench-todo-title" class="todo__title">我的待办</h2>
      <span v-if="total > 0" class="todo__total tabular">共 {{ total }} 项</span>
    </header>

    <ul v-if="active.length > 0" class="todo__list">
      <li v-for="item in active" :key="item.key" class="todo__item">
        <button type="button" class="todo__row" @click="emit('open', item.path)">
          <span class="todo__count tabular">{{ item.count }}</span>
          <span class="todo__label">{{ item.label }}</span>
          <span class="todo__arrow" aria-hidden="true">→</span>
        </button>
        <p class="todo__hint">{{ item.hint }}</p>
      </li>
    </ul>

    <!--
      两种"空"必须分开说，否则用户分不清是没有活干还是没权限：
      1. 有权限但全是 0 —— 正向空态（E-04），不给动作，避免为了点而点；
      2. 一条权限都没有 —— 说清是权限范围问题，指向对接人。
    -->
    <p v-else-if="visible.length > 0" class="todo__empty">
      {{ PAY_EMPTY_SCENARIO_TEXT['E-04'] }}
      <span class="todo__empty-note">当前权限范围内的 {{ visible.length }} 类待办均为 0 条。</span>
    </p>
    <p v-else class="todo__empty">
      当前账号没有任何待办的读取权限。
      <span class="todo__empty-note">
        待办按权限裁剪：{{ hiddenCount }} 类待办因此不显示。若需要处理进件或结算，请向平台管理员申请对应权限码。
      </span>
    </p>

    <footer v-if="active.length > 0 && hiddenCount > 0" class="todo__foot">
      另有 {{ hiddenCount }} 类待办不在你的权限范围内，因此整项不显示。
    </footer>
  </section>
</template>

<style scoped>
.todo {
  display: flex;
  flex-direction: column;
  padding: var(--space-4) var(--space-5) var(--space-5);
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
  transition:
    transform var(--dur-base, 240ms) var(--ease-out, ease),
    box-shadow var(--dur-base, 240ms) var(--ease-out, ease);
}

.todo:hover {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

.todo__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border);
}

.todo__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.todo__total {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.todo__list {
  padding: 0;
  margin: var(--space-2) 0 0;
  list-style: none;
}

.todo__item + .todo__item {
  border-top: 1px solid var(--border);
}

.todo__row {
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr) 12px;
  gap: var(--space-2);
  align-items: center;
  width: 100%;
  padding: var(--space-2) 0;
  font-family: inherit;
  text-align: left;
  background: none;
  border: 0;
  cursor: pointer;
}

/* 数字是主角：等宽 + 右对齐 + 字重压过标签（P3） */
.todo__count {
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-kpi-sm);
  letter-spacing: -0.02em;
  text-align: right;
}

.todo__label {
  color: var(--ink-2);
  font-size: var(--text-body);
}

.todo__arrow {
  color: var(--ink-4);
  font-size: var(--text-label);
}

.todo__row:hover .todo__label {
  color: var(--accent);
}

.todo__row:hover .todo__arrow {
  color: var(--accent);
}

.todo__hint {
  margin: 0 0 var(--space-2) 40px;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.todo__empty {
  padding: var(--space-6) 0 var(--space-2);
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
}

.todo__empty-note {
  display: block;
  margin-top: var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.todo__foot {
  padding-top: var(--space-3);
  margin-top: var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  border-top: 1px solid var(--border);
}
</style>
