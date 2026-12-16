<script setup lang="ts">
import { computed } from 'vue'
import { resolveDict, resolveStatus, type DictKind, type StatusKind } from '@pos-web/shared'

/**
 * 状态标签（F12 §3.4、§5.2）。
 *
 * 颜色与文字双通道；未知状态原样显示码值，绝不显示"失败"。
 * 视觉：软底胶囊，不用描边堆色——描边彩色标签是廉价后台的典型体征。
 *
 * 「原始码」判定（纯视觉，不改数据）：`resolveStatus` 对字典里没有的码
 * 原样返回 `label === code`。此时渲染成**中性灰胶囊 + 等宽字形**，让运营一眼
 * 看出"这是后端给了个我没见过的码"，而不是把 `ENABLED` 当成正常状态读过去。
 * 判据只用 view 的两个字段，不引入新的 props / 状态。
 */
const props = defineProps<{
  /** 状态字典（`status.ts` 的 36 类状态机状态）。与 `dict` 二选一。 */
  kind?: StatusKind
  /**
   * 业务字典（`dict/` 的类型/角色/任务码等非状态枚举）。
   *
   * 为什么允许 `dict`：页面上"状态"和"类型"在视觉上都是胶囊标签，
   * 让调用方为"渠道类型"去伪造一个 StatusKind 是错误抽象；
   * 两个入口共用同一套渲染与 `is-raw` 兜底，语义各自清晰。
   */
  dict?: DictKind
  code: string | null | undefined
}>()

const view = computed(() => {
  if (props.dict) {
    const found = resolveDict(props.dict, props.code)
    return { code: found.code, label: found.label, tone: found.tone, raw: found.raw }
  }
  const found = resolveStatus(props.kind ?? 'payment', props.code)
  return { ...found, raw: found.label === found.code && found.code !== '' }
})

/** 是否命中字典。未命中 = 原始码兜底样式（中性灰 + 等宽）。 */
const isRaw = computed(() => view.value.raw === true)
</script>

<template>
  <span
    class="pay-status-tag"
    :class="[`is-${view.tone}`, { 'is-raw': isRaw }]"
    :data-code="view.code"
    :data-tone="view.tone"
    :data-raw="isRaw ? 'true' : undefined"
    :title="isRaw ? `后端状态码：${view.code}` : undefined"
  >
    {{ view.label }}
  </span>
</template>

<style scoped>
/* ── 状态胶囊：软底 + 同色文字 + 前置 6px 实心点，三通道（底色/文字/形状） ──
 * 为什么去掉描边：彩色 1px 描边胶囊在密集表格里会形成"彩色噪点带"，
 * 20 行并排时整列发花。改用 8% 软底后，语义仍靠色相 + 文字双通道成立。
 * 高度固定 22px、行高 22px：与表格 48px 行高配套，纵向永远居中对齐。 */
.pay-status-tag {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding: 0 8px;
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  font-variant-numeric: tabular-nums;
  line-height: 22px;
  white-space: nowrap;
  background: var(--surface-2);
  border: 0;
  border-radius: var(--radius-pill);
  transition: background-color var(--dur-fast) var(--ease-out);
}

/* 圆点用 currentcolor：换 tone 时点和字同色，不需要重复写颜色 */
.pay-status-tag::before {
  flex: 0 0 auto;
  width: 6px;
  height: 6px;
  content: '';
  background: currentcolor;
  border-radius: 50%;
  opacity: 0.9;
}

.pay-status-tag.is-success {
  color: var(--up);
  background: var(--up-soft);
}

.pay-status-tag.is-processing {
  color: var(--info);
  background: var(--info-soft);
}

/* 处理中：圆点呼吸，是"还在动"的唯一动效信号；减少动态时静止 */
.pay-status-tag.is-processing::before {
  animation: pay-status-pulse 1.6s var(--ease-in-out) infinite;
}

.pay-status-tag.is-warning {
  color: var(--warn);
  background: var(--warn-soft);
}

.pay-status-tag.is-error {
  color: var(--down);
  background: var(--down-soft);
}

.pay-status-tag.is-default {
  color: var(--ink-3);
  background: var(--surface-2);
}

/* ── 原始码兜底：中性灰胶囊 + 等宽字形 + 虚点 ────────────────────
 * 为什么必须单独一套：字典未命中的 `ENABLED` / `DISABLED` 若也渲染成
 * 普通胶囊，运营会把它当"正常状态"读过去（诊断 §2.2 的真实缺陷）。
 * 三个区分信号：
 *   1. 等宽字形 —— 一眼看出"这是机器码不是人话"；
 *   2. 中性灰底 —— 绝不占用 success/warn/error 任一语义色；
 *   3. 虚点（虚线圆）—— 与实心点区分，表示"状态未知"。 */
.pay-status-tag.is-raw {
  color: var(--tag-raw-ink);
  font-family: var(--font-mono);
  font-weight: var(--weight-medium);
  font-size: var(--text-micro);
  letter-spacing: 0;
  background: var(--tag-raw-bg);
}

.pay-status-tag.is-raw::before {
  width: 6px;
  height: 6px;
  background: transparent;
  border: 1px dashed currentcolor;
  border-radius: 50%;
  opacity: 0.9;
}

@keyframes pay-status-pulse {
  0%,
  100% {
    opacity: 0.45;
  }

  50% {
    opacity: 1;
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-status-tag.is-processing::before {
    animation: none;
  }
}
</style>
