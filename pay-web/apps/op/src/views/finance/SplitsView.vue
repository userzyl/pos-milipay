<script setup lang="ts">
import { session } from '@/stores/instance'
import { PayPageState } from '@pos-web/ui'
import SettleSplitPanel from './SettleSplitPanel.vue'

/**
 * P-OP-33 分账（需求 §10.2）。
 *
 * 独立成页而非并入结算：`finance.split.create` 独立的读权限，
 * 并入会让只有分账权限的人再次被结算权限卡在菜单外（原缺陷复发）。
 *
 * 页面必须守住的规则由 Panel 实现，这里只写清两条最容易做错的：
 * 上限 = min(渠道上限, 商户授权额度, 平台风控限额)，**任一为空按 0 计**；
 * 退款时**先分账回退，回退成功后再退本金**。
 */
const auth = session().auth
const canRead = auth.can('finance.split.create')
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <h1 class="page__title">分账</h1>
      <p class="page__hint">
        分账上限取三来源最小值：渠道上限、商户授权额度、平台风控限额。任一为空按 0 计——没授权就是没同意，
        不能替商户做主。退款时先发分账回退，回退成功再退本金。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有分账权限，所以这里不显示任何分账记录。这不是没有分账，请联系管理员为你开通「分账」权限。"
    />

    <SettleSplitPanel v-else />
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
