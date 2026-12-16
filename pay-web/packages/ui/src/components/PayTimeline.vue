<script setup lang="ts">
import type { PayTimelineEvent } from '../types'

/**
 * 纵向事件流（降级、告警、轨迹）。
 *
 * 事件顺序由页面决定，组件不排序；时间与文案已由页面格式化。
 */
withDefaults(
  defineProps<{
    events: readonly PayTimelineEvent[]
    label?: string
    emptyText?: string
  }>(),
  {
    label: '',
    emptyText: '暂无事件'
  }
)
</script>

<template>
  <div class="pay-timeline" :aria-label="label || undefined">
    <ol v-if="events.length > 0" class="pay-timeline__list">
      <li
        v-for="(event, index) in events"
        :key="`${event.time}-${index}`"
        class="pay-timeline__item"
        :class="`is-${event.tone ?? 'neutral'}`"
      >
        <span class="pay-timeline__rail" aria-hidden="true">
          <span class="pay-timeline__dot" />
        </span>
        <div class="pay-timeline__body">
          <div class="pay-timeline__head">
            <strong class="pay-timeline__title">{{ event.title }}</strong>
            <time class="pay-timeline__time tabular">{{ event.time }}</time>
          </div>
          <p v-if="event.detail" class="pay-timeline__detail">{{ event.detail }}</p>
        </div>
      </li>
    </ol>
    <p v-else class="pay-timeline__empty">{{ emptyText }}</p>
  </div>
</template>

<style scoped>
/* ── 事件流：1px 轨道 + 8px 实心点 ────────────────────────────
 * 轨道用 border-strong（比行分隔线深一档），否则在浅底上会断成虚线感。
 * 点的圆环用 surface-1（卡片底）而不是 bg，才能"咬断"轨道 —— 这是
 * 时间轴上唯一需要精确的地方：点必须看起来压在线上，而不是贴在线旁。 */
.pay-timeline__list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-timeline__item {
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr);
  gap: var(--space-3);
}

.pay-timeline__rail {
  position: relative;
  display: flex;
  justify-content: center;
}

.pay-timeline__rail::before {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 1px;
  content: '';
  background: var(--border-strong);
}

.pay-timeline__item:last-child .pay-timeline__rail::before {
  bottom: calc(100% - 14px);
}

.pay-timeline__dot {
  position: relative;
  z-index: 1;
  width: 9px;
  height: 9px;
  margin-top: 6px;
  background: var(--ink-4);
  border: 2px solid var(--surface-1);
  border-radius: var(--radius-pill);
  box-shadow: 0 0 0 1px var(--border-strong);
}

.pay-timeline__item.is-up .pay-timeline__dot {
  background: var(--up);
  box-shadow: 0 0 0 1px var(--up-border);
}

.pay-timeline__item.is-down .pay-timeline__dot {
  background: var(--down);
  box-shadow: 0 0 0 1px var(--down-border);
}

.pay-timeline__item.is-warn .pay-timeline__dot {
  background: var(--warn);
  box-shadow: 0 0 0 1px var(--warn-border);
}

.pay-timeline__body {
  padding-bottom: var(--space-4);
}

.pay-timeline__item:last-child .pay-timeline__body {
  padding-bottom: 0;
}

.pay-timeline__head {
  display: flex;
  gap: var(--space-3);
  align-items: baseline;
  justify-content: space-between;
}

.pay-timeline__title {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-body);
  line-height: 1.5;
}

/* 时间降一级 + ink-3：它是索引，不是内容 */
.pay-timeline__time {
  flex: 0 0 auto;
  color: var(--ink-3);
  font-size: var(--text-micro);
  font-variant-numeric: tabular-nums;
}

.pay-timeline__detail {
  margin: var(--space-1) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}

.pay-timeline__empty {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
