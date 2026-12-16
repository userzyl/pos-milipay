<script setup lang="ts">
import { computed } from 'vue'
import { formatMoney } from '@pos-web/shared'

/**
 * 金额展示组件（F12 §3.4）。
 *
 * 只渲染服务端 `*_display` 或按整数分生成展示串，不做除法、不做 `toFixed`。
 */
const props = withDefaults(
  defineProps<{
    amountFen?: number | null
    display?: string | null
    placeholder?: string
    grouping?: boolean
  }>(),
  {
    amountFen: null,
    display: null,
    placeholder: '—',
    grouping: true
  }
)

const text = computed(() =>
  formatMoney(
    { amountFen: props.amountFen, display: props.display },
    { placeholder: props.placeholder, grouping: props.grouping }
  )
)
</script>

<template>
  <span class="pay-amount">{{ text }}</span>
</template>

<style scoped>
/* ── 金额：等宽 + 紧字距 + 禁止换行 ────────────────────────────
 * 三件事只在金额上做（不要在普通文本上做）：
 *   1. tabular-nums：小数点上下对齐，一列金额能"扫"着读；
 *   2. 负字距 -0.015em：数字本身字宽富余，收紧后更紧凑也更像数据；
 *   3. 不换行：金额被折断成两行是最严重的可读性事故。
 * 颜色与字号由使用方决定（卡片里是 ink-1，状态行里可能是 up/down）。 */
.pay-amount {
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
  white-space: nowrap;
}
</style>
