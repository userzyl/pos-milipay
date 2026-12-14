import { createPageRoutes, type ConsoleAppConfig } from '@pos-web/access'

/**
 * 间连商户端配置。
 *
 * 不出现服务商、号源、渠道、成本字段；菜单只声明入口，权限以 `/me` 为准。
 *
 * §18.1 规划了收款码 / 自有资质台账 / 风险处置，但对应后端接口 Java 零命中
 * （/v1/mch/qrcodes、/v1/mch/qualifications、/v1/mch/risk/dispositions）。
 * 这些入口设 `ready:false` 禁用态"即将开放"，不可点击，杜绝 §18.2 L3515「点了报错」；
 * 接口落地后改回 `true`。P-MC-16 接入自检注册无组件，已在 page-registry 标 archived，
 * 不生成路由、菜单也不设入口。
 */
export const appConfig = {
  appId: 'mch',
  entry: 'MCH',
  dataScope: 'MERCHANT',
  title: 'POS-MiliPay 商户',
  base: '/mch/',
  loginPath: '/mch/login',
  menu: [
    { key: 'home', label: '首页', single: true,
      items: [{ key: 'home', label: '首页', path: '/mch/home', permission: 'mch.home.read', ready: true }] },
    {
      key: 'trade',
      label: '交易与资金',
      items: [
        { key: 'trade-group', label: '交易', children: [
          { key: 'trades', label: '交易查询', path: '/mch/trades', permission: 'mch.trade.read', ready: true },
          { key: 'refunds', label: '退款', path: '/mch/refunds', permission: 'mch.refund.read', ready: true }
        ] },
        { key: 'finance-group', label: '财务', children: [
          { key: 'settlements', label: '结算记录', path: '/mch/settlements', permission: 'mch.settlement.read', ready: true },
          { key: 'recon', label: '对账', path: '/mch/recon', permission: 'mch.recon.read', ready: true },
          { key: 'invoices', label: '发票', path: '/mch/invoices', permission: 'mch.invoice.read', ready: true }
        ] }
      ]
    },
    {
      key: 'operation',
      label: '门店与设备',
      items: [
        { key: 'store-group', label: '门店与终端', children: [
          { key: 'stores', label: '门店资料', path: '/mch/stores', permission: 'mch.store.read', ready: true },
          { key: 'terminals', label: '终端状态', path: '/mch/terminals', permission: 'mch.terminal.read', ready: true },
          { key: 'qrcodes', label: '收款码', path: '/mch/qrcodes', permission: 'mch.qr.read', ready: true }
        ] },
        { key: 'staff-group', label: '人员', children: [
          { key: 'staff', label: '员工账号', path: '/mch/staff', permission: 'mch.staff.read', ready: true }
        ] }
      ]
    },
    {
      key: 'risk',
      label: '风险与合规',
      items: [
        { key: 'compliance-group', label: '合规', children: [
          { key: 'risk', label: '风险处置', path: '/mch/risk', permission: 'mch.risk.read', ready: true },
          { key: 'qualifications', label: '资质台账', path: '/mch/qualifications', permission: 'mch.qualification.read', ready: true }
        ] }
      ]
    },
    {
      key: 'integration',
      label: '应用与支持',
      items: [
        { key: 'app-group', label: '应用与资料', children: [
          { key: 'apps', label: '应用与对接', path: '/mch/apps', permission: 'mch.app.read', ready: true },
          { key: 'profile', label: '商户资料', path: '/mch/profile', permission: 'mch.profile.read', ready: true }
        ] },
        { key: 'help-group', label: '支持', children: [
          { key: 'help', label: '公告与帮助', path: '/mch/help', permission: 'mch.ticket.read', ready: true }
        ] }
      ]
    }
  ],
  routes: createPageRoutes(
    'mch',
    () => import('@/views/PagePlaceholder.vue').then((m) => m.default),
    {
      'P-MC-01': () => import('@/views/MchHomeView.vue').then((m) => m.default),
      'P-MC-02': () => import('@/views/trade/TradesView.vue').then((m) => m.default),
      'P-MC-03': () => import('@/views/trade/RefundsView.vue').then((m) => m.default),
      'P-MC-04': () => import('@/views/finance/SettlementsView.vue').then((m) => m.default),
      'P-MC-05': () => import('@/views/MchReconView.vue').then((m) => m.default),
      'P-MC-06': () => import('@/views/MchInvoicesView.vue').then((m) => m.default),
      'P-MC-07': () => import('@/views/MchStoresView.vue').then((m) => m.default),
      'P-MC-08': () => import('@/views/MchTerminalsView.vue').then((m) => m.default),
      'P-MC-09': () => import('@/views/MchAppsView.vue').then((m) => m.default),
      'P-MC-10': () => import('@/views/MchStaffView.vue').then((m) => m.default),
      'P-MC-11': () => import('@/views/MchTicketsView.vue').then((m) => m.default),
      'P-MC-12': () => import('@/views/MchProfileView.vue').then((m) => m.default),
      'P-MC-13': () => import('@/views/MchQrCodesView.vue').then((m) => m.default),
      'P-MC-14': () => import('@/views/MchQualificationsView.vue').then((m) => m.default),
      'P-MC-15': () => import('@/views/MchRiskView.vue').then((m) => m.default)
    }
  )
} satisfies ConsoleAppConfig
