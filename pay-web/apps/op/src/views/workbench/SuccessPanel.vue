<script setup lang="ts">
import { computed } from 'vue'
import { PayRing, type PayRingSegment } from '@pos-web/ui'
import type { WorkbenchSuccess } from '@/api/workbench'

/**
 * 今日支付成功率（工作台新增）。
 *
 * 口径与 fixtures/服务端一致：分母 = 今日全部下单，含处理中与未知态。
 * 环上同时给出「成功 / 未知 / 其他」三段，避免把未知态洗成成功。
 */
const props = defineProps<{ success?: WorkbenchSuccess }>()

const other = computed(() => {
  const data = props.success
  if (!data) return 0
  return Math.max(0, data.total - data.success - data.unknown)
})

const segments = computed<readonly PayRingSegment[]>(() => {
  const data = props.success
  if (!data) return []
  const list: PayRingSegment[] = [
    { label: '成功', value: data.success, tone: 'up' },
    { label: '未知态', value: data.unknown, tone: 'warn' },
    { label: '其他', value: other.value, tone: 'neutral' }
  ]
  return list.filter((item) => item.value > 0)
})
</script>

<template>
  <section v-if="success" class="succ" aria-labelledby="succ-title">
    <header class="succ__head">
      <h2 id="succ-title" class="succ__title">今日支付成功率</h2>
      <span class="succ__hint">分母含未知态</span>
    </header>

    <div class="succ__body">
      <PayRing :segments="segments" label="今日支付成功率构成" unit="笔" :size="116" />
      <div class="succ__stats">
        <p class="succ__rate tabular">{{ success.rate }}</p>
        <dl class="succ__list">
          <div><dt>成功</dt><dd class="tabular">{{ success.success }} 笔</dd></div>
          <div><dt>未知态</dt><dd class="tabular">{{ success.unknown }} 笔</dd></div>
          <div><dt>今日下单</dt><dd class="tabular">{{ success.total }} 笔</dd></div>
        </dl>
      </div>
    </div>

    <p class="succ__note">{{ success.hint }}</p>
  </section>
</template>

<style scoped>
.succ {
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

.succ__head {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  justify-content: space-between;
}

.succ__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-section);
}

.succ__hint {
  color: var(--ink-4);
  font-size: var(--text-caption);
}

.succ__body {
  display: flex;
  gap: var(--space-4);
  align-items: center;
}

.succ__stats {
  min-width: 0;
}

.succ__rate {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-kpi-sm);
  line-height: 1.1;
}

.succ__list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: var(--space-2) 0 0;
}

.succ__list div {
  display: flex;
  gap: var(--space-2);
  justify-content: space-between;
  color: var(--ink-3);
  font-size: var(--text-caption);
}

.succ__list dd {
  margin: 0;
  color: var(--ink-2);
}

.succ__note {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-caption);
}

@media (width <= 520px) {
  .succ__body {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
