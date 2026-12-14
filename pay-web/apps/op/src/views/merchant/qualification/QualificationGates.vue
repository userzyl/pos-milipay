<script setup lang="ts">
import type { CategoryGate } from '@/api/qualification'

/**
 * 类目开通闸门（`QualificationsView` 子组件，需求 §6.12）。
 *
 * 三个结果必须分开显示：**可开通 / 缺件 / 已过期**。
 * 合并成"不满足条件"会让商户不知道该补哪一张证——
 * 而"缺件"和"已过期"的处理动作完全不同（补交 vs 续期）。
 */
defineProps<{
  gates: readonly CategoryGate[]
}>()
</script>

<template>
  <section class="gates">
    <h2 class="gates__title">类目开通闸门</h2>
    <p class="gates__note">
      类目不是"有证就能开"，而是"该必备资质齐备且未过期"。缺件与已过期分开列出，
      因为处理动作不同：缺件要补交，过期要续期。
    </p>

    <ul class="gate-list">
      <li
        v-for="gate in gates"
        :key="gate.category_code"
        class="gate"
        :class="gate.openable ? 'is-open' : 'is-blocked'"
      >
        <header class="gate__head">
          <strong class="gate__name">{{ gate.category_name }}</strong>
          <span class="gate__state">{{ gate.openable ? '可开通' : '不可开通' }}</span>
        </header>

        <div v-if="!gate.openable" class="gate__reasons">
          <p v-if="gate.missing.length > 0" class="gate__reason">
            缺件：{{ gate.missing.join('、') }}
          </p>
          <p v-if="gate.expired.length > 0" class="gate__reason">
            已过期：{{ gate.expired.join('、') }}
          </p>
        </div>
      </li>
    </ul>

    <p v-if="gates.length === 0" class="gates__empty">
      还没有可判定的类目。类目必备资质规则由平台配置，商户提交资质后才会出现判定结果。
    </p>
  </section>
</template>

<style scoped>
.gates {
  padding: var(--space-4) var(--space-5);
  margin-top: var(--space-4);
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.gates__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.gates__note {
  margin: 0 0 var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.gate-list {
  display: grid;
  gap: var(--space-2);
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  margin: 0;
  padding: 0;
  list-style: none;
}

.gate {
  padding: var(--space-2) var(--space-3);
  background: var(--bg);
  border: 1px solid var(--border);
  border-left: 3px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.gate.is-open {
  border-left-color: var(--up);
}

.gate.is-blocked {
  border-left-color: var(--warn);
}

.gate__head {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  justify-content: space-between;
}

.gate__name {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.gate__state {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.gate.is-open .gate__state {
  color: var(--up);
}

.gate.is-blocked .gate__state {
  color: var(--warn);
}

.gate__reasons {
  margin-top: 4px;
}

.gate__reason {
  margin: 0;
  color: var(--ink-2);
  font-size: 11px;
  line-height: 1.6;
}

.gates__empty {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
