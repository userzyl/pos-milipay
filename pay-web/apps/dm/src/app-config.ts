import { createPageRoutes, type ConsoleAppConfig } from '@pos-web/access'

/**
 * 直连商户端配置。
 *
 * 与商户端共用组件，靠数据域与能力集切换；对服务商完全不可见。
 *
 * §18.1 明确规划了本端 4 页（签约关系 / 独立结算 / 合单 / 对账），但后端整页零命中
 * （P-DM-06..09 的专属接口均未落地）。因此这些入口设 `ready:false` 禁用态
 * "即将开放"，不可点击 → 不出现 §18.2 L3515「点了报错」；接口落地后改回 `true`。
 * 否则一刀切移除会丢掉 §18.1 已确认的首发页面结构。
 */
export const appConfig = {
  appId: 'dm',
  entry: 'DM',
  dataScope: 'DIRECT_MERCHANT',
  title: 'POS-MiliPay 直连商户',
  base: '/dm/',
  loginPath: '/dm/login',
  menu: [
    { key: 'home', label: '首页', single: true,
      items: [{ key: 'home', label: '首页', path: '/dm/home', permission: 'dm.home.read', ready: true }] },
    {
      key: 'trade',
      label: '交易与资金',
      items: [
        { key: 'trade-group', label: '交易与结算', children: [
          { key: 'trades', label: '交易查询', path: '/dm/trades', permission: 'dm.trade.read', ready: true },
          { key: 'settlements', label: '结算记录', path: '/dm/settlements', permission: 'dm.settlement.read', ready: true },
          { key: 'recon', label: '对账与差异', path: '/dm/recon', permission: 'dm.settlement.read', ready: true }
        ] },
        { key: 'settle-group', label: '结算配置', children: [
          { key: 'settle-config', label: '门店与独立结算', path: '/dm/settle-config', permission: 'dm.settlement.read', ready: true }
        ] }
      ]
    },
    {
      key: 'capability',
      label: '签约与能力',
      items: [
        { key: 'cap-group', label: '签约与能力', children: [
          { key: 'channel-sign', label: '渠道签约关系', path: '/dm/channel-sign', permission: 'dm.profile.read', ready: true },
          { key: 'combine', label: '合单能力', path: '/dm/combine', permission: 'dm.profile.read', ready: true }
        ] }
      ]
    },
    {
      key: 'integration',
      label: '应用与资料',
      items: [
        { key: 'app-group', label: '应用与资料', children: [
          { key: 'apps', label: '应用与对接', path: '/dm/apps', permission: 'dm.app.read', ready: true },
          { key: 'profile', label: '商户资料', path: '/dm/profile', permission: 'dm.profile.read', ready: true }
        ] }
      ]
    }
  ],
  routes: createPageRoutes(
    'dm',
    () => import('@/views/PagePlaceholder.vue').then((m) => m.default),
    {
      'P-DM-01': () => import('@/views/DmHomeView.vue').then((m) => m.default),
      'P-DM-02': () => import('@/views/DmTradesView.vue').then((m) => m.default),
      'P-DM-03': () => import('@/views/DmSettlementsView.vue').then((m) => m.default),
      'P-DM-04': () => import('@/views/DmAppsView.vue').then((m) => m.default),
      'P-DM-05': () => import('@/views/DmProfileView.vue').then((m) => m.default),
      'P-DM-06': () => import('@/views/DmChannelSignView.vue').then((m) => m.default),
      'P-DM-07': () => import('@/views/DmSettleConfigView.vue').then((m) => m.default),
      'P-DM-08': () => import('@/views/DmCombineView.vue').then((m) => m.default),
      'P-DM-09': () => import('@/views/DmReconView.vue').then((m) => m.default)
    }
  )
} satisfies ConsoleAppConfig
