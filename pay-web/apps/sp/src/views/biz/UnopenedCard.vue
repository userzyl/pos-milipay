<script setup lang="ts">
/**
 * 未开通能力卡片（08 §8.4）：说明缺什么、为什么现在看不到、下一步找谁。
 *
 * 不摆假数据、不给假按钮——后端契约未建时，前端只如实说明边界。
 */
defineProps<{
  title: string
  missing: string
  impact: string
  next: string
}>()
</script>

<template>
  <article class="unopened">
    <header class="unopened__head">
      <strong>{{ title }}</strong>
      <span class="unopened__tag">未开通</span>
    </header>
    <dl class="unopened__list">
      <div>
        <dt>缺什么</dt>
        <dd>{{ missing }}</dd>
      </div>
      <div>
        <dt>影响</dt>
        <dd>{{ impact }}</dd>
      </div>
      <div>
        <dt>下一步</dt>
        <dd>{{ next }}</dd>
      </div>
    </dl>
  </article>
</template>

<style scoped>
.unopened {
  padding: 16px 18px;
  background: var(--bg);
  border: 1px dashed var(--border);
  border-radius: var(--radius-md);
}

.unopened__head {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 10px;
}

.unopened__head strong {
  color: var(--ink-1);
  font-size: var(--text-body);
}

.unopened__tag {
  padding: 1px 8px;
  color: var(--ink-3);
  font-size: 11px;
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
}

.unopened__list {
  display: grid;
  gap: 8px;
  margin: 0;
}

.unopened__list div {
  display: grid;
  grid-template-columns: 56px minmax(0, 1fr);
  gap: 10px;
}

.unopened__list dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.unopened__list dd {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
