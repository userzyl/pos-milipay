<script setup lang="ts">
import { computed } from 'vue'
import { formatDate } from '@pos-web/shared'
import { TRIAL_DAYS, TRIAL_REMIND_DAYS, shouldRemindConvert, type TrialStatus } from '@/api/partner-onboard'

/**
 * 试用倒计时（需求 §5.1.1 第⑥步「到期前 7 天提醒」）。
 *
 * 只回答一个问题："我还能用多久、到期会怎样"。
 * 转正四项在 `TrialRequirementList.vue`——两件事拆开，因为它们的紧急度不同：
 * 倒计时是**时间压力**，四项是**待办清单**，混在一起会互相稀释。
 *
 * 剩余天数以文字给出（数字 + "天"），颜色高亮只做辅助，灰化后仍可读（A-01-a）。
 */
const props = defineProps<{ status: TrialStatus }>()

const remaining = computed(() => props.status.remaining_days)
const remind = computed(() => shouldRemindConvert(remaining.value))
const expired = computed(() => remaining.value <= 0)

/** 进度条宽度按 30 天口径算，仅作视觉参照；数值本身单独以文字给出。 */
const usedPercent = computed(() => {
  const used = TRIAL_DAYS - remaining.value
  const clamped = used < 0 ? 0 : used > TRIAL_DAYS ? TRIAL_DAYS : used
  return Math.round((clamped / TRIAL_DAYS) * 100)
})
</script>

<template>
  <div class="clock">
    <section class="clock__card" :class="{ 'is-urgent': remind, 'is-expired': expired }">
      <p class="clock__label">剩余试用天数</p>
      <p class="clock__value">
        <strong>{{ remaining }}</strong>
        <span class="clock__unit">天</span>
      </p>
      <p class="clock__dates">
        开始 {{ formatDate(status.started_at) }} · 到期 {{ formatDate(status.expire_at) }}
      </p>
      <div class="clock__bar" role="img" :aria-label="`试用期已使用 ${usedPercent}%`">
        <span class="clock__fill" :style="{ width: `${usedPercent}%` }" aria-hidden="true" />
      </div>
    </section>

    <p v-if="expired" class="clock__alert is-expired">
      试用已到期。账户转「欠费（ARREARS）」并按 L1 提醒处理，<strong>不会立即冻结</strong>；
      数据保留 90 天，超期按注销流程处置。补齐转正四项即可恢复正式权限。
    </p>
    <p v-else-if="remind" class="clock__alert">
      仅剩 {{ remaining }} 天（≤{{ TRIAL_REMIND_DAYS }} 天为提醒窗口）。
      到期未转正会转「欠费（ARREARS）」并走 L1，<strong>不直接冻结</strong>；
      建议现在就补齐下面缺失项并发起转正。
    </p>
  </div>
</template>

<style scoped>
.clock__card {
  padding: 16px 18px;
  margin-bottom: var(--space-3);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.clock__card.is-urgent {
  background: var(--warn-soft);
  border-color: var(--warn-border);
}

.clock__card.is-expired {
  background: var(--down-soft);
  border-color: var(--down-border);
}

.clock__label {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.clock__value {
  margin: 2px 0;
  color: var(--ink-1);
  font-variant-numeric: tabular-nums;
  font-size: 34px;
  line-height: 1.15;
}

.clock__value strong {
  font-weight: 600;
}

.clock__unit {
  margin-left: 4px;
  color: var(--ink-3);
  font-size: var(--text-body);
}

.clock__card.is-urgent .clock__value {
  color: var(--warn);
}

.clock__card.is-expired .clock__value {
  color: var(--down);
}

.clock__dates {
  margin: 4px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.clock__bar {
  height: 6px;
  margin-top: var(--space-3);
  overflow: hidden;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.clock__fill {
  display: block;
  height: 100%;
  background: var(--accent);
  border-radius: var(--radius-pill);
}

.clock__card.is-urgent .clock__fill {
  background: var(--warn);
}

.clock__card.is-expired .clock__fill {
  background: var(--down);
}

.clock__alert {
  padding: 10px 12px;
  margin: 0 0 var(--space-3);
  color: var(--warn);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.clock__alert.is-expired {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}
</style>
