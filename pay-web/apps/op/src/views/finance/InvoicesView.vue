<script setup lang="ts">
import { session } from '@/stores/instance'
import { PayPageState } from '@pos-web/ui'
import SettleInvoicePanel from './SettleInvoicePanel.vue'

/**
 * P-OP-31 发票（需求 §11.5）。
 *
 * 独立成页：`finance.invoice.read` 是财务开票岗的权限码。
 * 业务规则：价税分离；罚没与违约金单独科目、单独开票、不与其他科目互抵。
 */
const auth = session().auth
const canRead = auth.can('finance.invoice.read')
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <h1 class="page__title">发票</h1>
      <p class="page__hint">
        价税分离：金额、税率、税额分别记录。罚没与违约金是单独科目，单独开票，不与其他科目互抵。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有查看发票的权限，所以这里不显示任何发票。这不是没有发票，请联系管理员为你开通「发票查看」权限。"
    />

    <SettleInvoicePanel v-else />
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
