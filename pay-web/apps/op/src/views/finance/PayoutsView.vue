<script setup lang="ts">
import { computed } from 'vue'
import { PayPageState, PayTabs, type PayTabItem } from '@pos-web/ui'
import { session } from '@/stores/instance'
import SettlePayoutPanel from './SettlePayoutPanel.vue'
import SettleAccountPanel from './SettleAccountPanel.vue'

/**
 * P-OP-29 划付与账户（需求 §10.3、§10.4）。
 *
 * 为什么把「划付」与「账户」放在同一页（裁决见 docs/ux/财务页签拆分落地单 §2）：
 * 余额变化的**主因就是划付**——分开两页时，财务看到"余额少了 80 万"却看不到
 * "刚划付了 80 万"，必然再点一次菜单去对撞。同页才能一条视线答完"为什么少了这笔钱"。
 *
 * 拆出独立页面的理由是**权限码独立**：`finance.payout.read` 不该被
 * `finance.settlement.read` 卡住（原缺陷：只持划付权限的岗位进不了菜单）。
 */
const auth = session().auth
const canPayout = auth.can('finance.payout.read')
const canAccount =
  auth.can('finance.settlement.balanceread') || auth.can('finance.settlement.flowread')

const tab = computed<'payout' | 'account'>(() => (canPayout ? 'payout' : 'account'))

const tabs = computed<readonly PayTabItem[]>(() => {
  const items: PayTabItem[] = []
  if (canPayout) items.push({ key: 'payout', label: '划付指令' })
  if (canAccount) items.push({ key: 'account', label: '账户与流水' })
  return items
})

const active = computed(() => tabs.value[0]?.key ?? 'payout')
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <h1 class="page__title">划付与账户</h1>
      <p class="page__hint">
        划付双人复核，不设金额阈值；余额变化主因是划付，因此账户与流水同页。结算范围只含可结算金额：
        争议冻结、在途、待对账、已挂账差异一律不进。
      </p>
    </header>

    <PayPageState
      v-if="tabs.length === 0"
      state="forbidden"
      description="当前账号既没有划付权限、也没有账户查看权限，所以这里不显示任何内容。这不是没有数据，请联系管理员为你开通「划付」或「账户余额」权限。"
    />

    <template v-else>
      <PayTabs v-if="tabs.length > 1" v-model="tab" :items="tabs" label="划付与账户页签" />
      <SettlePayoutPanel v-if="active === 'payout' || tabs.length === 1" />
      <SettleAccountPanel v-if="tabs.length > 1 && active === 'account'" />
    </template>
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
@keyframes glass-rise {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.glass-page.page-enter {
  animation: glass-rise var(--dur-base, 420ms) var(--ease-out, cubic-bezier(0.22, 0.61, 0.36, 1))
    both;
}

.glass-page :deep(.pay-stat-strip),
.glass-page :deep(.pay-query-form),
.glass-page :deep(.pay-data-table),
.glass-page :deep(.pay-tabs),
.glass-page :deep(.pay-detail-panel),
.glass-page :deep(.pay-page-state),
.glass-page :deep(.form-grid),
.glass-page :deep(.block),
.glass-page :deep(.card) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

.glass-page .page__title,
.glass-page :deep(.pane__title),
.glass-page :deep(.block__title),
.glass-page :deep(.card__title) {
  background: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  background-clip: text;
  color: transparent;
  -webkit-background-clip: text;
}

.glass-page :deep(.pay-stat-strip__item.is-lead) {
  background: var(--brand-gradient-soft, var(--accent-soft));
}

.glass-page :deep(.pay-data-table__table th) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.1));
  backdrop-filter: blur(10px);
}

.glass-page :deep(.pay-data-table__table td) {
  background: transparent;
}

.glass-page :deep(.pay-data-table__table tbody tr:hover td) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
}

.glass-page :deep(.pay-query-form__submit),
.glass-page :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  border-color: transparent;
}

.glass-page :deep(.pay-query-form__submit:hover:not(:disabled)),
.glass-page
  :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid):hover:not(:disabled)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  box-shadow: 0 8px 22px var(--accent-soft, rgba(58, 49, 184, 0.22));
  filter: brightness(1.06);
}

.glass-page :deep(.pay-stat-strip) {
  transition:
    transform var(--dur-base, 240ms) var(--ease-out, ease),
    box-shadow var(--dur-base, 240ms) var(--ease-out, ease);
}

.glass-page :deep(.pay-stat-strip:hover) {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */
.glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
  animation: glass-rise var(--dur-base, 360ms) var(--ease-out, ease) both;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(1)) {
  animation-delay: 30ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(2)) {
  animation-delay: 60ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(3)) {
  animation-delay: 90ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(4)) {
  animation-delay: 120ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(5)) {
  animation-delay: 150ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(6)) {
  animation-delay: 180ms;
}

@media (width <= 720px) {
  .glass-page :deep(.pay-stat-strip) {
    grid-template-columns: 1fr;
  }

  .glass-page :deep(.pay-stat-strip__item + .pay-stat-strip__item)::before {
    display: none;
  }

  .glass-page :deep(.pay-query-form) {
    flex-direction: column;
    align-items: stretch;
  }
}

@media (prefers-reduced-motion: reduce) {
  .glass-page.page-enter,
  .glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
    animation: none;
  }

  .glass-page :deep(.pay-stat-strip) {
    transition: none;
  }
}
/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */
.glass-page :deep(.create),
.glass-page :deep(.form),
.glass-page :deep(.stepbar) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */
.glass-page :deep(.pay-drawer__panel) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
  border-left: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  box-shadow: var(--glass-shadow, 0 24px 60px rgba(15, 23, 42, 0.2));
  backdrop-filter: blur(22px) saturate(1.2);
}

.glass-page :deep(.pay-drawer__scrim) {
  background: var(--scrim, rgba(5, 9, 20, 0.42));
  backdrop-filter: blur(4px);
}

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */
.glass-page :deep(.pay-query-form:focus-within) {
  border-color: var(--glass-border, rgba(255, 255, 255, 0.28));
  box-shadow:
    var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14)),
    0 0 0 3px var(--accent-soft, rgba(58, 49, 184, 0.18));
}

@media (width <= 720px) {
  .glass-page .page__header {
    flex-direction: column;
  }

  .glass-page .page__actions,
  .glass-page .page__header-actions {
    align-items: flex-start;
    justify-content: flex-start;
    width: 100%;
  }
}

</style>
