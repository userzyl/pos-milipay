<script setup lang="ts">
import { computed } from 'vue'
import type { ChainNode, ChainNodeState } from '@/api/workbench'

/**
 * 九节点主链路条（需求 §1.4 P0 闭环）。
 *
 * 存在的理由：工作台不能是"4 张卡片 + 1 张表"。九节点是一条有先后依赖的链，
 * 必须让人一眼看出**哪一环在出问题、上一环是否已经拖住了下一环**。
 *
 * 交互口径：整行是一个 `<button>`，不是"标题链 + 尾链"两条——
 * 一条链两个可点目标会让键盘用户每环多停一次（9 环 = 18 个 tab 停靠点）。
 *
 * 视觉约束（docs/design/视觉设计系统 §6）：
 * - 状态只用 `-soft` 软底 + 同色深字，不用描边彩色标签（A3）；
 * - 不加行级入场动画（A6），不做 hover 抬升（A2），只变背景色；
 * - 本组件不出现主按钮（A12：一屏最多 1 个）。
 */
const props = defineProps<{
  nodes: readonly ChainNode[]
}>()

const emit = defineEmits<{ open: [path: string] }>()

const STATE_LABEL: Readonly<Record<ChainNodeState, string>> = {
  healthy: '正常',
  alert: '告警',
  error: '异常'
}

/** 严重度权重：异常 > 告警 > 正常。取值与 fixtures 侧 `severity()` 口径一致。 */
const RANK: Readonly<Record<ChainNodeState, number>> = { error: 0, alert: 1, healthy: 2 }

/** 头部概览：先说结论（几环出事），再让人自己往下找。 */
const summary = computed(() => {
  const counts: Record<ChainNodeState, number> = { error: 0, alert: 0, healthy: 0 }
  for (const node of props.nodes) counts[node.state] += 1
  const parts: string[] = []
  if (counts.error > 0) parts.push(`${counts.error} 环异常`)
  if (counts.alert > 0) parts.push(`${counts.alert} 环告警`)
  if (parts.length === 0) return '九节点全部正常'
  return `${parts.join(' · ')}（共 ${props.nodes.length} 环）`
})

/** 第一个卡住的环节：链路的价值是"从哪断的"，不是"哪几环绿"。 */
const firstBroken = computed<ChainNode | null>(() => {
  const sorted = [...props.nodes].sort((left, right) => RANK[left.state] - RANK[right.state])
  const worst = sorted[0]
  return worst && worst.state !== 'healthy' ? worst : null
})
</script>

<template>
  <section class="rail" aria-labelledby="chain-rail-title">
    <header class="rail__head">
      <div>
        <h2 id="chain-rail-title" class="rail__title">九节点主链路</h2>
        <p class="rail__hint">
          租户开通 → 渠道号源 → … → 通知凭证；点任一环节进入对应页面
        </p>
      </div>
      <p class="rail__summary" :class="{ 'is-quiet': !firstBroken }">{{ summary }}</p>
    </header>

    <p v-if="firstBroken" class="rail__breakpoint">
      当前最紧的一环是
      <strong>第 {{ firstBroken.node_no }} 环「{{ firstBroken.name }}」</strong>：{{
        firstBroken.detail
      }}
    </p>

    <ol class="rail__list">
      <li v-for="node in nodes" :key="node.node_no" class="rail__item">
        <button
          type="button"
          class="rail__node"
          :class="`is-${node.state}`"
          :data-node="node.node_no"
          @click="emit('open', node.target_path)"
        >
          <span class="rail__index tabular" aria-hidden="true">
            {{ String(node.node_no).padStart(2, '0') }}
          </span>
          <span class="rail__body">
            <span class="rail__row">
              <span class="rail__name">{{ node.name }}</span>
              <span class="rail__state" :class="`is-${node.state}`">
                {{ STATE_LABEL[node.state] }}
              </span>
              <span class="rail__metric tabular">{{ node.metric }}</span>
              <span class="rail__go" aria-hidden="true">→</span>
            </span>
            <span class="rail__detail">
              {{ node.detail }}
              <span class="rail__target">（进入{{ node.target_label }}）</span>
            </span>
          </span>
        </button>
      </li>
    </ol>
  </section>
</template>

<style scoped>
.rail {
  padding: var(--space-4) var(--space-5) var(--space-4);
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
  transition:
    transform var(--dur-base, 240ms) var(--ease-out, ease),
    box-shadow var(--dur-base, 240ms) var(--ease-out, ease);
}

.rail:hover {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

.rail__head {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border);
}

.rail__title {
  margin: 0 0 var(--space-1);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.rail__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.rail__summary {
  margin: 0;
  color: var(--warn);
  font-weight: 500;
  font-size: var(--text-label);
  white-space: nowrap;
}

.rail__summary.is-quiet {
  color: var(--ink-3);
}

/* 断点提示：把"最紧的一环"顶到人眼前，不让人自己在九行里找红色 */
.rail__breakpoint {
  padding: var(--space-2) var(--space-3);
  margin: var(--space-3) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label-sm);
  line-height: 1.65;
  background: var(--panel-2);
  border-left: 3px solid var(--warn);
  border-radius: var(--radius-xs);
}

.rail__breakpoint strong {
  color: var(--ink-1);
  font-weight: 600;
}

.rail__list {
  padding: 0;
  margin: var(--space-2) 0 0;
  list-style: none;
}

.rail__item {
  border-bottom: 1px solid var(--border);
}

.rail__item:last-child {
  border-bottom: 0;
}

/* 整行一个可点目标：文字链只有一条，键盘停靠点 9 个而不是 18 个 */
.rail__node {
  display: grid;
  grid-template-columns: 26px minmax(0, 1fr);
  gap: var(--space-3);
  align-items: start;
  width: 100%;
  padding: var(--space-2) var(--space-1);
  font-family: inherit;
  text-align: left;
  background: none;
  border: 0;
  border-radius: var(--radius-xs);
  cursor: pointer;
  transition: background var(--dur-1) var(--ease-out);
}

.rail__node:hover {
  background: var(--row-hover);
}

/* 环节序号 + 连接竖线：形成链条的连续感；不画箭头堆图标（A4） */
.rail__index {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 20px;
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label-sm);
  background: var(--panel-2);
  border-radius: var(--radius-xs);
}

.rail__item:not(:last-child) .rail__index::after {
  position: absolute;
  top: 24px;
  left: 50%;
  width: 1px;
  height: calc(100% + 10px);
  content: '';
  background: var(--border-strong);
}

.rail__body {
  display: block;
  min-width: 0;
}

.rail__row {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
}

.rail__name {
  color: var(--ink-1);
  font-weight: 500;
  font-size: var(--text-body);
}

.rail__node:hover .rail__name {
  color: var(--accent);
}

/* 状态标签：软底 + 同色深字，不用描边（A3） */
.rail__state {
  flex: 0 0 auto;
  padding: 0 var(--space-2);
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label-sm);
  line-height: 17px;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.rail__state.is-healthy {
  color: var(--up);
  background: var(--up-soft);
}

.rail__state.is-alert {
  color: var(--warn);
  background: var(--warn-soft);
}

.rail__state.is-error {
  color: var(--down);
  background: var(--down-soft);
}

/* 关键数字右对齐：整列小数点成一条竖线，扫读时眼睛不用重新定位（P3） */
.rail__metric {
  margin-left: auto;
  color: var(--ink-2);
  font-weight: 500;
  font-size: var(--text-label);
  white-space: nowrap;
}

.rail__go {
  color: var(--ink-4);
  font-size: var(--text-label-sm);
}

.rail__node:hover .rail__go {
  color: var(--accent);
}

.rail__detail {
  display: block;
  margin-top: 2px;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

/* 目标页名做成弱提示：它说明"点进去看什么"，不参与竞争 */
.rail__target {
  color: var(--ink-4);
}

.rail__node.is-error .rail__index {
  color: var(--down);
  background: var(--down-soft);
}

.rail__node.is-alert .rail__index {
  color: var(--warn);
  background: var(--warn-soft);
}

@media (width <= 900px) {
  .rail__row {
    flex-wrap: wrap;
  }

  .rail__metric {
    margin-left: 0;
  }
}
</style>
