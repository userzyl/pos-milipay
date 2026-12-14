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
.pay-timeline__list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.pay-timeline__item {
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr);
  gap: 10px;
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
  bottom: 50%;
}

.pay-timeline__dot {
  position: relative;
  z-index: 1;
  width: 9px;
  height: 9px;
  margin-top: 6px;
  background: var(--chart-2);
  border: 2px solid var(--bg);
  border-radius: var(--radius-pill);
  box-shadow: 0 0 0 1px var(--border-strong);
}

.pay-timeline__item.is-up .pay-timeline__dot {
  background: var(--up);
}

.pay-timeline__item.is-down .pay-timeline__dot {
  background: var(--down);
}

.pay-timeline__item.is-warn .pay-timeline__dot {
  background: var(--warn);
}

.pay-timeline__body {
  padding-bottom: 14px;
}

.pay-timeline__head {
  display: flex;
  gap: 10px;
  align-items: baseline;
  justify-content: space-between;
}

.pay-timeline__title {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.pay-timeline__time {
  flex: 0 0 auto;
  color: var(--ink-3);
  font-size: 11px;
}

.pay-timeline__detail {
  margin: 4px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.pay-timeline__empty {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
