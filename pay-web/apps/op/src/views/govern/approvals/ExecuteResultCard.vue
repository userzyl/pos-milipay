<script setup lang="ts">
import { formatDateTime } from '@pos-web/shared'
import type { ExecuteResult } from '@/api/approval-execute'

/**
 * 执行结果卡：`before → after` 对比（需求 §3.11）。
 *
 * 这张卡是"执行"这一步**存在的全部意义**：审批人说"同意调价到 0.36%"，
 * 执行完必须能指着屏幕说"确实从 0.38% 变成了 0.36%"。没有这层对比，
 * 执行就退化成点一下按钮，操作者只能相信它生效了。
 *
 * 顺带把执行人与执行时间标出来：审计要能回答"谁在什么时候让它生效的"。
 */
defineProps<{ result: ExecuteResult }>()

const emit = defineEmits<{ close: [] }>()
</script>

<template>
  <section class="result" aria-label="执行结果">
    <header class="result__head">
      <span class="result__glyph" aria-hidden="true">✓</span>
      <div class="result__title-wrap">
        <h3 class="result__title">已执行并回写目标对象</h3>
        <p class="result__sub">
          {{ result.approval_no }}
          <span v-if="result.target_no"> · {{ result.target_type }} {{ result.target_no }}</span>
        </p>
      </div>
      <button type="button" class="result__close" @click="emit('close')">关闭</button>
    </header>

    <div class="result__diff">
      <div class="result__side">
        <span class="result__label">执行前</span>
        <span class="result__value is-before">{{ result.before ?? '—' }}</span>
      </div>
      <span class="result__arrow" aria-hidden="true">→</span>
      <div class="result__side">
        <span class="result__label">执行后</span>
        <span class="result__value is-after">{{ result.after ?? '—' }}</span>
      </div>
    </div>

    <dl class="result__meta">
      <div>
        <dt>执行人</dt>
        <dd>{{ result.executed_by ?? '—' }}</dd>
      </div>
      <div>
        <dt>执行时间</dt>
        <dd>{{ formatDateTime(result.executed_at) }}</dd>
      </div>
    </dl>

    <p v-if="result.note" class="result__note">{{ result.note }}</p>
  </section>
</template>

<style scoped>
.result {
  padding: 14px 16px;
  margin-bottom: var(--space-3);
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-md);
}

.result__head {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--up-border);
}

.result__glyph {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--up);
  font-size: 12px;
  background: var(--bg);
  border-radius: var(--radius-pill);
}

.result__title-wrap {
  flex: 1;
}

.result__title {
  margin: 0;
  color: var(--up);
  font-weight: 600;
  font-size: var(--text-body);
}

.result__sub {
  margin: 2px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.result__close {
  padding: 2px 10px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.result__diff {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  padding: var(--space-3) 0;
}

.result__side {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 120px;
}

.result__label {
  color: var(--ink-3);
  font-size: 11px;
}

.result__value {
  color: var(--ink-1);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  font-size: 18px;
}

.result__value.is-before {
  color: var(--ink-3);
  text-decoration: line-through;
}

.result__value.is-after {
  color: var(--up);
}

.result__arrow {
  color: var(--ink-4);
  font-size: 16px;
}

.result__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-5);
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.result__meta div {
  display: flex;
  gap: 6px;
}

.result__meta dt {
  color: var(--ink-3);
}

.result__meta dd {
  margin: 0;
  color: var(--ink-2);
  font-variant-numeric: tabular-nums;
}

.result__note {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.65;
}
</style>
