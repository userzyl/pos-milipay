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
.pay-amount {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
</style>
