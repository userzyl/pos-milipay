<script setup lang="ts">
import { computed } from 'vue'
import { PayBars, PAY_EMPTY_SCENARIO_TEXT, type PayBarItem } from '@pos-web/ui'
import type { ChannelSplitItem } from '@/api/workbench'

/**
 * 渠道成功率横向条形（工作台第二排可视化）。
 *
 * 复用组件库的 PayBars：条形按 100% 绝对刻度归一（不是"谁最高谁满格"），
 * 这样跨天看同一张图时长度才有可比性。成功率由服务端随 channel_split 下发
 * （分母含失败与未知态），页面只把已格式化的串转成绘图数值，不重新算比例。
 */
const props = defineProps<{ items: readonly ChannelSplitItem[] }>()

function rateOf(item: ChannelSplitItem): number {
  const parsed = Number.parseFloat(item.success_rate ?? '')
  return Number.isFinite(parsed) ? parsed : 0
}

const bars = computed<readonly PayBarItem[]>(() =>
  [...props.items]
    .sort((left, right) => rateOf(right) - rateOf(left))
    .map((item) => {
      const rate = rateOf(item)
      const tone = rate >= 95 ? 'up' : rate >= 80 ? 'warn' : 'down'
      const total = item.total_count ?? item.count + item.unknown_count
      const detail = `成功 ${item.count} 笔 / 今日 ${total} 笔`
      return {
        label: item.channel_name,
        value: rate,
        max: 100,
        tone,
        hint:
          item.unknown_count > 0 ? `${detail} · 另有 ${item.unknown_count} 笔未回执` : detail
      }
    })
)
</script>

<template>
  <section class="rate" aria-labelledby="workbench-rate-title">
    <header class="rate__head">
      <h2 id="workbench-rate-title" class="rate__title">渠道成功率</h2>
      <span class="rate__note">分母含未回执与失败订单</span>
    </header>

    <PayBars
      :items="bars"
      label="今日各渠道支付成功率"
      unit="%"
      :empty-text="PAY_EMPTY_SCENARIO_TEXT['E-02']"
    />
  </section>
</template>

<style scoped>
.rate {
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

.rate__head {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  justify-content: space-between;
}

.rate__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-section);
}

.rate__note {
  color: var(--ink-4);
  font-size: var(--text-caption);
}
</style>
