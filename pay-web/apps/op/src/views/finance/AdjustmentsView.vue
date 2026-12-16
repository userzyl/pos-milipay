<script setup lang="ts">
import { computed } from 'vue'
import { session } from '@/stores/instance'
import { PayPageState } from '@pos-web/ui'
import SettleInvoicePanel from './SettleInvoicePanel.vue'

/**
 * P-OP-32 调账与冲正（需求 §11.4、§17T）。
 *
 * 与发票同源（`SettleInvoicePanel` 内含调账与冲正动作），但**独立成页**：
 * `finance.adjust.create` 是调账经办岗的权限码，与开票岗不是同一批人。
 *
 * 两条硬规则写进页面：冲正是等额反向凭证（原单不删、不改金额）；调账必须双人复核。
 */
const auth = session().auth
const canAdjust = auth.can('finance.adjust.create')
const canInvoice = auth.can('finance.invoice.read')
const canAny = computed(() => canAdjust || canInvoice)
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <h1 class="page__title">调账与冲正</h1>
      <p class="page__hint">
        冲正不是删单：它是等额反向凭证，原单保留、金额不改。调账必须双人复核，一人记账、另一人复核后才入账。
      </p>
    </header>

    <PayPageState
      v-if="!canAny"
      state="forbidden"
      description="当前账号没有调账或开票权限，所以这里不显示任何凭证。这不是没有凭证，请联系管理员为你开通「调账经办」或「发票查看」权限。"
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
