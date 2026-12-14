<script setup lang="ts">
/**
 * 恢复说明（`DmDeactivatePanel` 子组件）。
 *
 * 核心事实只有一条，但它最容易被误解成"恢复 = 回到停用前"：
 * **恢复后合单能力不自动恢复**，须重新满足四前置。
 *
 * 为什么不能自动恢复：申请停用期间渠道协议可能已到期、风控可能仍在限制、
 * 独立结算可能已被改配置——自动恢复等于绕过四前置，恢复后立刻能合单就会产生违规交易。
 */
defineProps<{
  status: string
}>()
</script>

<template>
  <section class="block">
    <h3 class="block__title">恢复：合单能力不会自动回来</h3>
    <p class="note">
      恢复后<strong>合单能力不自动恢复</strong>，须重新满足四前置（协议允许 · 渠道支持 · 风控通过 ·
      独立结算已配置）后在能力配置里手动开启。
      自动恢复等于绕过四前置：渠道协议可能已到期、风控可能仍在限制，
      恢复后直接能合单就会产生违规交易。
    </p>
    <p class="note">
      当前状态：{{ status }}。恢复只解冻入口，<strong>不会</strong>把停用期间的挂账一并处理。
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

.note {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}

.note strong {
  color: var(--warn);
}
</style>
