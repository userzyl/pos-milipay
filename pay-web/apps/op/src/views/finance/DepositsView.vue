<script setup lang="ts">
import { session } from '@/stores/instance'
import { PayPageState } from '@pos-web/ui'
import SettleGuaranteePanel from './SettleGuaranteePanel.vue'

/**
 * P-OP-34 保证金（需求 §10.4）。
 *
 * 独立成页 + 独立权限码 `finance.deposit.*`：
 * 保证金是**负债科目**、可退、不计收入，退还需双人复核，
 * 敏感度不低于调账。原先复用 `finance.settlement.write`（语义是"结算单计算"）
 * 等于让结算单计算权限能操作负债科目，属敏感度错配。
 */
const auth = session().auth
const canRead = auth.can('finance.deposit.read')
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <h1 class="page__title">保证金</h1>
      <p class="page__hint">
        保证金是负债科目：可退、不计收入。缴纳、冻结、抵扣、退还四个动作各生成流水；抵扣只限欠费、罚款、赔付三类，
        必须留原因与审批单号；退还需双人复核。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有查看保证金的权限，所以这里不显示任何保证金记录。这不是没有保证金，请联系管理员为你开通「保证金查看」权限。"
    />

    <SettleGuaranteePanel v-else />
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 14px;
}

.page__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-title);
}

.page__hint {
  max-width: 78ch;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-body);
  line-height: 1.7;
}

/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
