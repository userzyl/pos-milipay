import { createPageRoutes, type ConsoleAppConfig } from '@pos-web/access'

/**
 * 平台运营端配置。
 *
 * `entry` 只声明登录入口，不构成权限；数据域以 `/me` 返回为准。
 * `ready` 不再一律写 `true`：后端整页缺失但 §18.1 明确规划的入口设 `ready:false`
 * （"即将开放"禁用态，不可点击 → 不会出现 §18.2 L3515「点了报错」）；AUD 闭环后改回 `true`。
 *
 * 注册表已扩展至 80 页（P-OP-17..34 由主理人登记），路由由 `createPageRoutes` 统一生成；
 * 本轮实现的组件通过 overrides 注入，未实现的继续走 `PagePlaceholder` 占位。
 */
const FROZEN_ROUTES = createPageRoutes(
  'op',
  () => import('@/views/PagePlaceholder.vue').then((m) => m.default),
  {
    'P-OP-01': () => import('@/views/channel/ChannelsView.vue').then((m) => m.default),
    'P-OP-02': () => import('@/views/merchant/ServiceProvidersView.vue').then((m) => m.default),
    'P-OP-03': () => import('@/views/merchant/MerchantsView.vue').then((m) => m.default),
    'P-OP-04': () => import('@/views/merchant/DirectMerchantsView.vue').then((m) => m.default),
    'P-OP-05': () => import('@/views/route/RouteRulesView.vue').then((m) => m.default),
    'P-OP-06': () => import('@/views/trade/TradeOrdersView.vue').then((m) => m.default),
    'P-OP-07': () => import('@/views/finance/SettlementsView.vue').then((m) => m.default),
    'P-OP-08': () => import('@/views/risk/RiskRulesView.vue').then((m) => m.default),
    'P-OP-09': () => import('@/views/open/OpenAppsView.vue').then((m) => m.default),
    'P-OP-10': () => import('@/views/saas/PlansView.vue').then((m) => m.default),
    'P-OP-11': () => import('@/views/govern/GovernView.vue').then((m) => m.default),
    'P-OP-12': () => import('@/views/channel/SourcesView.vue').then((m) => m.default),
    'P-OP-13': () => import('@/views/finance/ProfitsView.vue').then((m) => m.default),
    'P-OP-14': () => import('@/views/saas/TenantsView.vue').then((m) => m.default),
    'P-OP-15': () => import('@/views/saas/BillsView.vue').then((m) => m.default),
    'P-OP-16': () => import('@/views/saas/RenewalsView.vue').then((m) => m.default),
    // 本轮实现（编号/路径/权限以 registry 为唯一来源）
    'P-OP-17': () => import('@/views/channel/ChannelEditView.vue').then((m) => m.default),
    'P-OP-18': () => import('@/views/channel/SourceEditView.vue').then((m) => m.default),
    'P-OP-19': () => import('@/views/channel/AllocationView.vue').then((m) => m.default),
    'P-OP-20': () => import('@/views/channel/MappingsView.vue').then((m) => m.default),
    'P-OP-21': () => import('@/views/channel/CredentialsView.vue').then((m) => m.default),
    'P-OP-22': () => import('@/views/channel/IntegrationView.vue').then((m) => m.default),
    'P-OP-23': () => import('@/views/sp/RateCenterView.vue').then((m) => m.default),
    'P-OP-24': () => import('@/views/govern/ExportsView.vue').then((m) => m.default),
    'P-OP-25': () => import('@/views/merchant/QualificationsView.vue').then((m) => m.default),
    'P-OP-26': () => import('@/views/merchant/DeactivateView.vue').then((m) => m.default),
    'P-OP-27': () => import('@/views/govern/LogsCenterView.vue').then((m) => m.default),
    'P-OP-28': () => import('@/views/govern/JobDefinitionsView.vue').then((m) => m.default),
    'P-OP-29': () => import('@/views/finance/PayoutsView.vue').then((m) => m.default),
    'P-OP-30': () => import('@/views/finance/ReconView.vue').then((m) => m.default),
    'P-OP-31': () => import('@/views/finance/InvoicesView.vue').then((m) => m.default),
    'P-OP-32': () => import('@/views/finance/AdjustmentsView.vue').then((m) => m.default),
    'P-OP-33': () => import('@/views/finance/SplitsView.vue').then((m) => m.default),
    'P-OP-34': () => import('@/views/finance/DepositsView.vue').then((m) => m.default)
  }
)

export const appConfig = {
  appId: 'op',
  entry: 'MGMT',
  dataScope: 'PLATFORM',
  title: 'POS-MiliPay 平台运营',
  base: '/admin/',
  loginPath: '/admin/login',
  menu: [
    {
      key: 'home',
      label: '首页',
      single: true,
      items: [{ key: 'home', label: '首页', path: '/admin/', ready: true }]
    },
    {
      key: 'channel',
      label: '渠道与号源',
      items: [
        {
          key: 'channel-manage',
          label: '渠道管理',
          children: [
            { key: 'channels', label: '渠道列表', path: '/admin/channel/channels', permission: 'channel.channel.read', ready: true },
            { key: 'mappings', label: '进件映射台账', path: '/admin/channel/mappings', permission: 'merchant.applyment.read', ready: true },
            { key: 'credentials', label: '凭证台账', path: '/admin/channel/credentials', permission: 'channel.credential.list', ready: true },
            { key: 'integration', label: '联调清单', path: '/admin/channel/integration', permission: 'channel.param.read', ready: true }
          ]
        },
        {
          key: 'source-group',
          label: '号源管理',
          children: [
            { key: 'sources', label: '号源列表', path: '/admin/channel/sources', permission: 'channel.source.read', ready: true },
            { key: 'allocation', label: '号源分配', path: '/admin/channel/allocation', permission: 'channel.source.read', ready: true }
          ]
        }
      ]
    },
    {
      key: 'merchant',
      label: '服务商与商户',
      items: [
        {
          key: 'sp-group',
          label: '服务商',
          children: [
            { key: 'sp', label: '服务商管理', path: '/admin/sp', permission: 'sp.profile.read', ready: true },
            { key: 'rates', label: '费率与分润', path: '/admin/finance/rates', permission: 'rate.version.read', ready: true }
          ]
        },
        {
          key: 'mch-group',
          label: '商户',
          children: [
            { key: 'mch', label: '间连商户', path: '/admin/mch', permission: 'merchant.profile.read', ready: true },
            { key: 'dm', label: '直连商户', path: '/admin/dm', permission: 'merchant.direct.read', ready: true },
            { key: 'qualifications', label: '商户资质', path: '/admin/mch/qualifications', permission: 'merchant.kyc.read', ready: true },
            { key: 'deactivate', label: '停用作业链', path: '/admin/mch/deactivate', permission: 'merchant.deactivate.list', ready: true }
          ]
        }
      ]
    },
    {
      key: 'trade',
      label: '交易与财务',
      items: [
        {
          key: 'trade-group',
          label: '交易',
          children: [
            { key: 'orders', label: '交易流水', path: '/admin/trade/orders', permission: 'trade.order.page', ready: true }
          ]
        },
        {
          key: 'finance-group',
          label: '财务',
          children: [
            { key: 'settlements', label: '结算单', path: '/admin/finance/settlements', permission: 'finance.settlement.read', ready: true },
            { key: 'payouts', label: '划付与账户', path: '/admin/finance/payouts', permission: 'finance.payout.read', ready: true },
            { key: 'recon', label: '对账与差异', path: '/admin/finance/recon', permission: 'finance.recon.read', ready: true },
            { key: 'invoices', label: '发票', path: '/admin/finance/invoices', permission: 'finance.invoice.read', ready: true },
            { key: 'adjustments', label: '调账与冲正', path: '/admin/finance/adjustments', permission: 'finance.adjust.create', ready: true },
            { key: 'splits', label: '分账', path: '/admin/finance/splits', permission: 'finance.split.create', ready: true },
            { key: 'deposits', label: '保证金', path: '/admin/finance/deposits', permission: 'finance.deposit.read', ready: true },
            { key: 'profit', label: '服务商分润', path: '/admin/sp/finance', permission: 'finance.profit.read', ready: true }
          ]
        }
      ]
    },
    {
      key: 'route-risk',
      label: '路由与风控',
      items: [
        { key: 'route-group', label: '路由', children: [
          { key: 'route', label: '路由规则', path: '/admin/route/rules', permission: 'route.rule.read', ready: true }
        ] },
        { key: 'risk-group', label: '风控与合规', children: [
          { key: 'risk', label: '风控规则', path: '/admin/risk/rules', permission: 'risk.rule.read', ready: true }
        ] }
      ]
    },
    {
      key: 'saas',
      label: '开放与商业化',
      items: [
        { key: 'open-group', label: '开放与集成', children: [
          { key: 'open', label: '开放应用', path: '/admin/open/apps', permission: 'open.app.read', ready: true }
        ] },
        { key: 'commerce-group', label: '商业化', children: [
          { key: 'plans', label: '套餐档位', path: '/admin/saas/plans', permission: 'saas.plan.read', ready: true },
          { key: 'tenants', label: '租户生命周期', path: '/admin/saas/tenants', permission: 'saas.tenant.page', ready: true },
          { key: 'bills', label: '月度账单', path: '/admin/saas/bills', permission: 'saas.bill.page', ready: true },
          { key: 'renewals', label: '续约推进', path: '/admin/saas/renewals', permission: 'saas.renewal.page', ready: true }
        ] }
      ]
    },
    {
      key: 'govern',
      label: '平台治理',
      items: [
        { key: 'gov-org', label: '人员与权限', children: [
          { key: 'accounts', label: '账号与角色', path: '/admin/govern', permission: 'gov.account.read', ready: true }
        ] },
        { key: 'gov-ops', label: '运营与审计', children: [
          { key: 'logs', label: '日志中心', path: '/admin/govern/logs', permission: 'gov.audit.log.search', ready: true },
          { key: 'exports', label: '导出中心', path: '/admin/govern/exports', permission: 'export.task.read', ready: true },
          { key: 'job-definitions', label: '任务定义', path: '/admin/govern/job-definitions', permission: 'job.definition.read', ready: true }
        ] }
      ]
    }
  ],
  routes: FROZEN_ROUTES
} satisfies ConsoleAppConfig
