<script setup lang="ts">
import { computed, ref } from 'vue'
import { formatDateTime } from '@pos-web/shared'
import { PAY_EMPTY_SCENARIO_TEXT } from '@pos-web/ui'
import type { ExceptionState, WorkbenchException } from '@/api/workbench'

/**
 * 最近异常（需求 §8.1：「只看成功率会被未知态掩盖真实问题」）。
 *
 * 因此**排序在服务端就按 处理中 → 待处置 → 失败 固定下来**，页面不再重排。
 * 若在页面排序，"处理中优先"这条业务规则就会散落到每个端各写一遍。
 */
const props = defineProps<{
  exceptions: readonly WorkbenchException[]
}>()

const emit = defineEmits<{ open: [path: string] }>()

type Filter = 'unknown' | 'all'
const filter = ref<Filter>('unknown')

const unknownCount = computed(
  () => props.exceptions.filter((item) => item.state === 'unknown').length
)

const rows = computed(() =>
  filter.value === 'unknown'
    ? props.exceptions.filter((item) => item.state === 'unknown')
    : props.exceptions
)

/**
 * 状态文案在这里写死，**不走 `resolveStatus`**：
 * 字典里没有 `UNKNOWN` 这个码，查不到时会原样回显 "UNKNOWN"，
 * 而界面上一律不得出现"未知"字样（需求 G2 / 五态规范 §5.5）。
 */
const STATE_LABEL: Readonly<Record<ExceptionState, string>> = {
  unknown: '处理中',
  pending: '待处置',
  failed: '支付失败'
}

const KIND_LABEL: Readonly<Record<WorkbenchException['kind'], string>> = {
  payment: '支付单',
  reconDiff: '对账差异'
}
</script>

<template>
  <section class="exc" aria-labelledby="workbench-exc-title">
    <header class="exc__head">
      <div>
        <h2 id="workbench-exc-title" class="exc__title">最近异常</h2>
        <p class="exc__hint">
          处理中排在失败之前：成功率会掩盖未知态，<strong>未知既不是成功也不是失败</strong>。
        </p>
      </div>
      <div class="exc__filter" role="group" aria-label="异常范围">
        <button
          type="button"
          class="exc__tab"
          :class="{ 'is-active': filter === 'unknown' }"
          :aria-pressed="filter === 'unknown'"
          @click="filter = 'unknown'"
        >
          处理中 <span class="tabular">{{ unknownCount }}</span>
        </button>
        <button
          type="button"
          class="exc__tab"
          :class="{ 'is-active': filter === 'all' }"
          :aria-pressed="filter === 'all'"
          @click="filter = 'all'"
        >
          全部 <span class="tabular">{{ exceptions.length }}</span>
        </button>
      </div>
    </header>

    <ul v-if="rows.length > 0" class="exc__list">
      <li v-for="item in rows" :key="item.no" class="exc__item" :data-state="item.state">
        <div class="exc__main">
          <span class="exc__no">{{ item.no }}</span>
          <span class="exc__kind">{{ KIND_LABEL[item.kind] }}</span>
          <span class="exc__tag" :class="`is-${item.state}`">{{ STATE_LABEL[item.state] }}</span>
          <span class="exc__amount tabular">{{ item.amount_display }}</span>
        </div>
        <p class="exc__title-text">{{ item.title }}</p>
        <div class="exc__meta">
          <span class="tabular">{{ formatDateTime(item.occurred_at) }}</span>
          <span>归属：{{ item.owner }}</span>
          <button type="button" class="exc__link" @click="emit('open', item.path)">
            去处置 →
          </button>
        </div>
      </li>
    </ul>

    <!-- 空态按场景说明原因，不写"暂无数据"（视觉规范 A9 / H3） -->
    <p v-else-if="filter === 'unknown'" class="exc__empty">
      {{ PAY_EMPTY_SCENARIO_TEXT['E-04'] }}
      <span class="exc__empty-note">
        近 7 天没有渠道已受理但未回执的订单。切换"全部"可看已明确失败的交易与待处置差异。
      </span>
      <button type="button" class="exc__link" @click="filter = 'all'">查看全部异常</button>
    </p>
    <p v-else class="exc__empty">
      近 7 天没有需要人工介入的异常记录。
      <span class="exc__empty-note">
        未知态、待处置差异与明确失败会在这里汇合；它们的处置路径不同，不合并成一个"异常数"。
      </span>
    </p>
  </section>
</template>

<style scoped>
.exc {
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

.exc:hover {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

.exc__head {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border);
}

.exc__title {
  margin: 0 0 var(--space-1);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.exc__hint {
  max-width: 640px;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.65;
}

.exc__hint strong {
  color: var(--ink-2);
  font-weight: 600;
}

.exc__filter {
  display: flex;
  gap: 2px;
  padding: 2px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.exc__tab {
  padding: 0 var(--space-3);
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  line-height: 26px;
  background: none;
  border: 0;
  border-radius: var(--radius-xs);
  cursor: pointer;
  transition:
    color var(--dur-1) var(--ease-out),
    background var(--dur-1) var(--ease-out);
}

.exc__tab.is-active {
  color: var(--ink-1);
  font-weight: 500;
  background: var(--bg);
  box-shadow: var(--shadow-1);
}

.exc__list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.exc__item {
  padding: var(--space-3) 0;
  border-bottom: 1px solid var(--border);
}

.exc__item:last-child {
  border-bottom: 0;
}

.exc__main {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.exc__no {
  color: var(--ink-1);
  font-weight: 500;
  font-size: var(--text-body);
  font-family: var(--font-mono);
}

/* 处理中/待处置用软底同色字，不用描边（A3） */
.exc__kind {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.exc__tag {
  padding: 0 var(--space-2);
  font-weight: 500;
  font-size: var(--text-label-sm);
  line-height: 18px;
  border-radius: var(--radius-pill);
}

.exc__tag.is-unknown {
  color: var(--info);
  background: var(--info-soft);
}

.exc__tag.is-pending {
  color: var(--warn);
  background: var(--warn-soft);
}

.exc__tag.is-failed {
  color: var(--down);
  background: var(--down-soft);
}

.exc__amount {
  margin-left: auto;
  color: var(--ink-1);
  font-weight: 500;
  font-size: var(--text-body);
}

.exc__title-text {
  margin: var(--space-1) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
}

.exc__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-1);
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.exc__link {
  padding: 0;
  margin-left: auto;
  color: var(--accent);
  font-family: inherit;
  font-size: var(--text-label-sm);
  background: none;
  border: 0;
  cursor: pointer;
}

.exc__link:hover {
  text-decoration: underline;
  text-underline-offset: 2px;
}

.exc__empty {
  padding: var(--space-6) 0 var(--space-2);
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
}

.exc__empty-note {
  display: block;
  margin: var(--space-2) 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.exc__empty .exc__link {
  margin-left: 0;
  font-size: var(--text-label);
}
</style>
