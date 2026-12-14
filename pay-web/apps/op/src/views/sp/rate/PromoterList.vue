<script setup lang="ts">
/**
 * 推广员清单（`AgentProfitPanel` 子组件）。
 *
 * 单独立块的理由容易被忽略：**推广员不进比率链**，它与代理是两种完全不同的
 * 分润机制——代理按比率逐级递减，推广员按业绩计酬、单独配规则。
 * 若与代理混在一张表里，会让人误以为推广员也参与三级递减。
 *
 * 因此这一块必须自己带标题与说明，而不是作为表格的附加列。
 */
export interface PromoterRow {
  readonly agent_no: string
  readonly agent_name: string
  readonly reward_rule: string | null
}

defineProps<{
  promoters: readonly PromoterRow[]
}>()
</script>

<template>
  <section class="promoter">
    <h3 class="promoter__title">推广员（不进比率链）</h3>
    <ul v-if="promoters.length > 0" class="promoter__list">
      <li v-for="promoter in promoters" :key="promoter.agent_no" class="promoter__item">
        <span class="promoter__name">{{ promoter.agent_name }}</span>
        <span class="promoter__no">{{ promoter.agent_no }}</span>
        <span class="promoter__rule">{{ promoter.reward_rule ?? '未配置计酬规则' }}</span>
      </li>
    </ul>
    <p v-else class="promoter__empty">
      该服务商还没有推广员。推广员按业绩计酬，单独配置规则，不参与二级/三级比率链。
    </p>
  </section>
</template>

<style scoped>
.promoter {
  padding: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.promoter__title {
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.promoter__list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.promoter__item {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: baseline;
  padding: var(--space-2) 0;
  border-top: 1px solid var(--border);
}

.promoter__name {
  color: var(--ink-1);
  font-size: var(--text-body);
}

.promoter__no {
  color: var(--ink-3);
  font-family: var(--font-mono);
  font-size: var(--text-label-sm);
}

.promoter__rule {
  color: var(--ink-2);
  font-size: var(--text-label);
}

.promoter__empty {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
