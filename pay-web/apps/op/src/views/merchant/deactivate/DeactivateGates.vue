<script setup lang="ts">
import type { ExecuteGate } from '@/api/deactivate'

/**
 * 审批闸门（`DeactivateView` 子组件，需求 §5.5 / §6.13.2）。
 *
 * 三道门的分工必须显式列出，因为它们回答的是三个不同的问题：
 * - 在途：每笔钱有没有归属人？（**不以清零为前置**）
 * - 承接人：退款/对账/结算/分润四项有没有人接？
 * - 审批步：是不是到了平台审批这一步？（审批通过才改状态）
 *
 * 合并成一句"条件不满足"是错的：操作者不知道要先去补哪一项。
 */
defineProps<{
  gates: readonly ExecuteGate[]
  blocked: boolean
  busy: boolean
  pending: boolean
  canAdvance: boolean
  canApprove: boolean
  actionErrors: readonly string[]
}>()

const emit = defineEmits<{
  advance: []
  decide: [decision: 'APPROVE' | 'REJECT']
}>()
</script>

<template>
  <section class="card">
    <h2 class="card__title">审批闸门</h2>
    <ul class="gates">
      <li v-for="gate in gates" :key="gate.key" :class="gate.passed ? 'is-ok' : 'is-blocked'">
        <span class="gates__mark" aria-hidden="true">{{ gate.passed ? '✓' : '✕' }}</span>
        <div>
          <strong>{{ gate.label }}</strong>
          <p>{{ gate.detail }}</p>
        </div>
      </li>
    </ul>

    <div v-if="actionErrors.length > 0" class="alert" role="alert">
      <p v-for="item in actionErrors" :key="item">{{ item }}</p>
    </div>

    <footer class="actions">
      <button
        v-if="canAdvance"
        type="button"
        class="button is-ghost"
        :disabled="busy || !pending"
        @click="emit('advance')"
      >
        推进到下一步
      </button>
      <button
        v-if="canApprove"
        type="button"
        class="button is-danger"
        :disabled="busy || blocked || !pending"
        @click="emit('decide', 'REJECT')"
      >
        驳回
      </button>
      <button
        v-if="canApprove"
        type="button"
        class="button"
        :disabled="busy || blocked || !pending"
        @click="emit('decide', 'APPROVE')"
      >
        审批通过并执行停用
      </button>
    </footer>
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

.card__title {
  margin: 0 0 12px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.gates {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.gates li {
  display: grid;
  gap: 10px;
  grid-template-columns: 18px 1fr;
  align-items: start;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
}

.gates li.is-ok {
  background: var(--up-soft);
}

.gates li.is-blocked {
  background: var(--warn-soft);
}

.gates__mark {
  font-weight: 700;
  text-align: center;
}

.gates li.is-ok .gates__mark {
  color: var(--up);
}

.gates li.is-blocked .gates__mark {
  color: var(--warn);
}

.gates strong {
  display: block;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.gates p {
  margin: 2px 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.6;
}

.alert {
  padding: 10px 12px;
  margin-top: 12px;
  color: var(--down);
  font-size: var(--text-label);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.alert p {
  margin: 0;
}

.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 14px;
}
</style>
