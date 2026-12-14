<script setup lang="ts">
import { computed } from 'vue'
import type { DmDeactivateReadinessView } from '@/api/dm-admin'
import { deactivateBlockers } from '@/api/dm-admin'

/**
 * 停用前置检查（`DmDeactivatePanel` 子组件）。
 *
 * 这一块回答"现在能不能停"。硬规则：**必须同时关闭合单能力**。
 * 只停主体不停合单，已合单交易会继续产生分账，停用后无人处理会形成挂账——
 * 这是需求 §7.1.4 把"合单"单列出来的原因，所以这里把三项前置逐条摆出来，
 * 而不是给一个"可以/不可以"的结论。
 */
const props = defineProps<{
  readiness: DmDeactivateReadinessView
  readAt: string
}>()

const blockers = computed(() =>
  deactivateBlockers({
    combine_enabled: props.readiness.combine_enabled,
    in_transit_combine_count: props.readiness.in_transit_combine_count,
    open_refund_count: props.readiness.open_refund_count
  })
)
</script>

<template>
  <section class="block">
    <h3 class="block__title">停用前置：三项必须清零</h3>
    <ul v-if="blockers.length > 0" class="blockers">
      <li v-for="blocker in blockers" :key="blocker">{{ blocker }}</li>
    </ul>
    <p v-else class="blockers is-clear">
      三项前置已满足：合单已关闭、无在途合单、无未结退款，可以停用。
    </p>
    <dl class="facts">
      <div>
        <dt>合单开关</dt>
        <dd>{{ readiness.combine_enabled ? '已开启（须先关闭）' : '已关闭' }}</dd>
      </div>
      <div>
        <dt>在途合单</dt>
        <dd>{{ readiness.in_transit_combine_count }} 笔</dd>
      </div>
      <div>
        <dt>在途合单金额</dt>
        <dd class="tabular">{{ readiness.in_transit_amount_display }}</dd>
      </div>
      <div>
        <dt>未结退款</dt>
        <dd>{{ readiness.open_refund_count }} 笔</dd>
      </div>
    </dl>
    <p class="facts__time">读取时间：{{ readAt }}（执行前请重新核对）</p>
    <p class="block__note">
      只停主体不停合单，已合单交易仍会继续产生分账，停用后无人处理会形成挂账——
      所以<strong>必须同时关闭合单能力</strong>，并逐笔处理在途合单与部分退款。
    </p>
  </section>
</template>

<style scoped>
.block {
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--panel-2);
  border-radius: var(--radius-md);
}

.block__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label-sm);
  letter-spacing: 0.06em;
}

.block__note {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}

.block__note strong {
  color: var(--warn);
}

.blockers {
  margin: 0 0 var(--space-2);
  padding-left: var(--space-4);
  color: var(--down);
  font-size: var(--text-label);
  line-height: 1.8;
}

.blockers.is-clear {
  padding-left: 0;
  color: var(--up);
  list-style: none;
}

.facts {
  display: grid;
  gap: var(--space-2) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  margin: var(--space-2) 0 0;
}

.facts dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.facts dd {
  margin: 2px 0 0;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.facts__time {
  margin: var(--space-2) 0 0;
  color: var(--ink-4);
  font-size: var(--text-label);
}
</style>
