<script setup lang="ts">
import { PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import SettleReconPanel from './SettleReconPanel.vue'

/**
 * P-OP-30 对账与差异（需求 §11）。
 *
 * 独立成页的理由：`finance.recon.read` / `finance.recon.diffread` 是差异处置专员
 * 的唯一权限码，不该被 `finance.settlement.read` 卡在菜单外。
 *
 * 页面本体由 `SettleReconPanel` 承担（批次 + 差异池 + 五动作处置），
 * 本视图只做权限门与说明，不重复实现业务。
 */
const auth = session().auth
const canRecon = auth.can('finance.recon.read') || auth.can('finance.recon.diffread')
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <h1 class="page__title">对账与差异</h1>
      <p class="page__hint">
        双层对账：渠道账单与平台流水先比总笔数、再比逐笔。差异八类、处置五动作全部双人复核，
        24 小时未处置自动进终态，不进结算。
      </p>
    </header>

    <PayPageState
      v-if="!canRecon"
      state="forbidden"
      description="当前账号没有查看对账批次的权限，所以这里不显示任何批次与差异。这不是没有数据，请联系管理员为你开通「对账查看」权限。"
    />

    <SettleReconPanel v-else />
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
  max-width: 76ch;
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
