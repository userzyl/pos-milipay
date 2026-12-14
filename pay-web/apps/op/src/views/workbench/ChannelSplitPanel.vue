<script setup lang="ts">
import { computed } from 'vue'
import { PAY_EMPTY_SCENARIO_TEXT } from '@pos-web/ui'
import type { ChannelSplitItem } from '@/api/workbench'

/**
 * 今日渠道分布（工作台右栏下半部）。
 *
 * 存在的理由：待办在"今天恰好没活"时会留下大片空白，而工作台最不该是空白。
 * 这里补的是真实结论——今天钱从哪几个渠道来、哪个渠道还有未回执。
 *
 * 视觉：条形只用单色 `--chart-1`，不做彩虹配色（A4）；
 * 长度只表达笔数占比，**不在前端算金额比例**（H2）。
 */
const props = defineProps<{
  items: readonly ChannelSplitItem[]
}>()

const max = computed(() => Math.max(0, ...props.items.map((item) => item.count)))

function percentOf(count: number): number {
  if (max.value <= 0) return 0
  return Math.max(2, Math.round((count / max.value) * 100))
}
</script>

<template>
  <section class="split" aria-labelledby="workbench-split-title">
    <header class="split__head">
      <h2 id="workbench-split-title" class="split__title">今日渠道分布</h2>
      <span class="split__note">按成功笔数排序</span>
    </header>

    <ul v-if="items.length > 0" class="split__list">
      <li v-for="item in items" :key="item.channel_code" class="split__row">
        <div class="split__top">
          <span class="split__name">{{ item.channel_name }}</span>
          <span class="split__count tabular">{{ item.count }} 笔</span>
        </div>
        <div class="split__track" aria-hidden="true">
          <span class="split__fill" :style="{ width: `${percentOf(item.count)}%` }" />
        </div>
        <div class="split__meta">
          <span class="tabular">{{ item.amount_display }}</span>
          <span v-if="item.unknown_count > 0" class="split__unknown">
            另有 {{ item.unknown_count }} 笔处理中
          </span>
        </div>
      </li>
    </ul>

    <p v-else class="split__empty">
      {{ PAY_EMPTY_SCENARIO_TEXT['E-02'] }}
      <span class="split__empty-note">
        今日截至现在没有成功交易。若门店已开始营业，请先确认终端在线与号源状态。
      </span>
    </p>
  </section>
</template>

<style scoped>
.split {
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

.split:hover {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

.split__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border);
}

.split__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.split__note {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.split__list {
  padding: 0;
  margin: var(--space-3) 0 0;
  list-style: none;
}

.split__row + .split__row {
  margin-top: var(--space-3);
}

.split__top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.split__name {
  color: var(--ink-2);
  font-size: var(--text-body);
}

.split__count {
  color: var(--ink-1);
  font-weight: 500;
  font-size: var(--text-label);
}

.split__track {
  height: 6px;
  margin: var(--space-1) 0;
  overflow: hidden;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

/* 单色条形：账务界面里颜色只用来表达状态，不用来表达"第几组"（A4） */
.split__fill {
  display: block;
  height: 100%;
  background: var(--chart-1);
  border-radius: var(--radius-pill);
}

.split__meta {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  justify-content: space-between;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.split__unknown {
  color: var(--info);
}

.split__empty {
  padding: var(--space-6) 0 var(--space-2);
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
}

.split__empty-note {
  display: block;
  margin-top: var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
