<script setup lang="ts">
import { DEACTIVATE_STEP_META } from '@/api/deactivate'
import type { DeactivateDetail } from '@/api/deactivate'

/**
 * 六步作业链（`DeactivateView` 子组件，需求 §5.5）。
 *
 * 顺序不可调换，四个理由并非"流程习惯"，每条都是踩出来的：
 * 1. 入口不冻结 → 一边清在途一边进新单，永远清不完；
 * 2. 以"在途清零"为前置 → 一笔永久未知就能把停用卡死；
 * 3. 兜底凭证需要审批人先行 → 顺序颠倒会签出无人负责的凭证；
 * 4. 报备撤销不可逆 → 必须放最后。
 *
 * 所以这一屏不只是画进度条，它要把"为什么不能跳步"写在旁边。
 */
defineProps<{
  detail: DeactivateDetail
}>()

function stepMark(step: { done: boolean; current: boolean }): string {
  if (step.done) return '✓'
  if (step.current) return '●'
  return '○'
}
</script>

<template>
  <section class="card">
    <header class="card__head">
      <h2 class="card__title">六步作业链 · {{ detail.order_no }}</h2>
      <span class="card__subject">
        {{ detail.subject_name }}（{{ detail.subject_type }}）
      </span>
    </header>

    <ol class="steps">
      <li
        v-for="(meta, index) in DEACTIVATE_STEP_META"
        :key="meta.code"
        :class="{
          'is-done': detail.steps[index]?.done,
          'is-current': detail.steps[index]?.current
        }"
        :aria-current="detail.steps[index]?.current ? 'step' : undefined"
      >
        <span class="steps__mark" aria-hidden="true">
          {{ stepMark(detail.steps[index] ?? { done: false, current: false }) }}
        </span>
        <span class="steps__no">第 {{ meta.no }} 步</span>
        <div class="steps__body">
          <strong>{{ meta.label }}</strong>
          <p>{{ meta.detail }}</p>
        </div>
      </li>
    </ol>

    <p class="chain-note">
      为什么不可调换：入口不冻结则一边清在途一边进新单；以"在途清零"为前置会让停用被一笔永久未知卡死；
      兜底凭证需要审批人先行；报备撤销不可逆，必须放在最后。
    </p>
  </section>
</template>

<style scoped>
.card {
  padding: 16px 18px;
  margin-bottom: 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.card__head {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 14px;
}

.card__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.card__subject {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.steps {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.steps li {
  display: grid;
  gap: 10px;
  grid-template-columns: 20px 60px 1fr;
  align-items: start;
  padding: 10px 12px;
  border-left: 2px solid var(--border);
}

.steps li.is-done {
  border-left-color: var(--up);
}

.steps li.is-current {
  background: var(--accent-soft);
  border-left-color: var(--accent);
}

.steps__mark {
  color: var(--ink-3);
  font-size: 13px;
  text-align: center;
}

.steps li.is-done .steps__mark {
  color: var(--up);
}

.steps li.is-current .steps__mark {
  color: var(--accent);
}

.steps__no {
  color: var(--ink-3);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.steps__body strong {
  display: block;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.steps__body p {
  margin: 2px 0 0;
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.6;
}

.chain-note {
  margin: 12px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
