import { createPageRoutes, type ConsoleAppConfig } from '@pos-web/access'

/**
 * 服务商端配置。
 *
 * 不出现渠道成本、路由规则、其他服务商数据；菜单只声明入口，权限以 `/me` 为准。
 */
export const appConfig = {
  appId: 'sp',
  entry: 'PARTNER',
  dataScope: 'SERVICE_PROVIDER',
  title: 'POS-MiliPay 服务商',
  base: '/partner/',
  loginPath: '/partner/login',
  menu: [
    { key: 'home', label: '首页', single: true,
      items: [{ key: 'home', label: '首页', path: '/partner/home', permission: 'sp.home.read', ready: true }] },
    {
      key: 'merchant',
      label: '商户经营',
      items: [
        { key: 'mch-group', label: '商户与进件', children: [
          { key: 'merchants', label: '名下商户', path: '/partner/merchants', permission: 'sp.merchant.read', ready: true },
          { key: 'deactivate', label: '商户停用申请', path: '/partner/merchant-deactivate', permission: 'sp.merchant.deactivate', ready: true },
          { key: 'qualifications', label: '资质台账', path: '/partner/qualifications', permission: 'sp.qualification.read', ready: true }
        ] },
        { key: 'source-group', label: '号源与路由', children: [
          { key: 'sources', label: '我的号源', path: '/partner/sources', permission: 'sp.source.read', ready: true },
          { key: 'source-alloc', label: '号源分配', path: '/partner/source-allocation', permission: 'sp.source.alloc', ready: true },
          { key: 'route', label: '路由可见范围', path: '/partner/route-view', permission: 'sp.route.view', ready: true }
        ] }
      ]
    },
    {
      key: 'finance',
      label: '分润与结算',
      items: [
        { key: 'profit-group', label: '分润', children: [
          { key: 'profits', label: '分润账单', path: '/partner/profit', permission: 'sp.profit.read', ready: true },
          { key: 'rate', label: '商户费率', path: '/partner/rate', permission: 'sp.rate.read', ready: true }
        ] },
        { key: 'settle-group', label: '结算与票据', children: [
          { key: 'settlements', label: '结算单', path: '/partner/settlements', permission: 'sp.settlement.read', ready: true },
          { key: 'invoices', label: '发票', path: '/partner/invoices', permission: 'sp.invoice.read', ready: true }
        ] }
      ]
    },
    {
      key: 'support',
      label: '组织与支持',
      items: [
        { key: 'org-group', label: '组织与权限', children: [
          { key: 'staff', label: '子账号与角色', path: '/partner/staff', permission: 'sp.staff.read', ready: true },
          { key: 'channel-auth', label: '渠道授权状态', path: '/partner/channel-auth', permission: 'sp.channelauth.read', ready: true }
        ] },
        { key: 'service-group', label: '商务与支持', children: [
          { key: 'agents', label: '代理与推广员', path: '/partner/agents', permission: 'sp.agent.read', ready: true },
          { key: 'trial', label: '试用与转正', path: '/partner/trial', permission: 'sp.trial.read', ready: true },
          { key: 'tickets', label: '公告与工单', path: '/partner/tickets', permission: 'sp.ticket.read', ready: true },
          { key: 'profile', label: '服务商资料', path: '/partner/profile', permission: 'sp.profile.self.read', ready: true }
        ] }
      ]
    }
  ],
  routes: createPageRoutes(
    'sp',
    () => import('@/views/PagePlaceholder.vue').then((m) => m.default),
    {
      'P-SP-01': () => import('@/views/PartnerHomeView.vue').then((m) => m.default),
      'P-SP-02': () => import('@/views/PartnerMerchantsView.vue').then((m) => m.default),
      'P-SP-03': () => import('@/views/PartnerSourcesView.vue').then((m) => m.default),
      'P-SP-04': () => import('@/views/PartnerRouteView.vue').then((m) => m.default),
      'P-SP-05': () => import('@/views/PartnerAgentsView.vue').then((m) => m.default),
      'P-SP-06': () => import('@/views/PartnerProfitsView.vue').then((m) => m.default),
      'P-SP-07': () => import('@/views/PartnerSettlementsView.vue').then((m) => m.default),
      'P-SP-08': () => import('@/views/PartnerInvoicesView.vue').then((m) => m.default),
      'P-SP-09': () => import('@/views/PartnerTicketsView.vue').then((m) => m.default),
      'P-SP-10': () => import('@/views/PartnerProfileView.vue').then((m) => m.default),
      'P-SP-11': () => import('@/views/PartnerDeactivateView.vue').then((m) => m.default),
      'P-SP-12': () => import('@/views/PartnerQualificationsView.vue').then((m) => m.default),
      'P-SP-13': () => import('@/views/PartnerAllocationView.vue').then((m) => m.default),
      'P-SP-14': () => import('@/views/PartnerRateView.vue').then((m) => m.default),
      'P-SP-15': () => import('@/views/PartnerStaffView.vue').then((m) => m.default),
      'P-SP-16': () => import('@/views/PartnerChannelAuthView.vue').then((m) => m.default)
    }
  )
} satisfies ConsoleAppConfig
