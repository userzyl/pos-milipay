<script setup lang="ts">
import type { TrialStatus } from '@/api/partner-onboard'
import TrialClock from './TrialClock.vue'
import TrialRequirementList from './TrialRequirementList.vue'

/**
 * 试用状态两段式展示（需求 §5.1.1 第⑤⑥步）。
 *
 * 本组件只做编排：倒计时（时间压力）与转正四项（待办清单）拆成两个子组件。
 * 拆开的理由是这两件事紧急度不同——混在一块时，用户会先读数字再读清单，
 * 而"还差费率确认书"才是真正需要他动手的部分。
 */
defineProps<{ status: TrialStatus }>()
</script>

<template>
  <div class="progress">
    <TrialClock :status="status" />
    <TrialRequirementList :status="status" />
  </div>
</template>

<style scoped>
.progress {
  display: block;
}
</style>
