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
    'P-OP-01': () => import('@/views/channel/list/ChannelListView.vue').then((m) => m.default),
    'P-OP-02': () => import('@/views/merchant/ServiceProvidersView.vue').then((m) => m.default),
    'P-OP-03': () => import('@/views/merchant/MerchantsView.vue').then((m) => m.default),
    'P-OP-04': () => import('@/views/merchant/DirectMerchantsView.vue').then((m) => m.default),
    'P-OP-05': () => import('@/views/route/rules/RouteRuleListView.vue').then((m) => m.default),
    'P-OP-06': () => import('@/views/trade/TradeOrdersView.vue').then((m) => m.default),
    'P-OP-07': () => import('@/views/finance/SettlementsView.vue').then((m) => m.default),
    'P-OP-08': () => import('@/views/risk/rules/RiskRuleListView.vue').then((m) => m.default),
    'P-OP-09': () => import('@/views/open/OpenAppsView.vue').then((m) => m.default),
    'P-OP-10': () => import('@/views/saas/PlansView.vue').then((m) => m.default),
    'P-OP-11': () => import('@/views/govern/GovernView.vue').then((m) => m.default),
    'P-OP-12': () => import('@/views/channel/SourcesView.vue').then((m) => m.default),
    'P-OP-13': () => import('@/views/finance/ProfitsView.vue').then((m) => m.default),
    'P-OP-14': () => import('@/views/saas/TenantsView.vue').then((m) => m.default),
    'P-OP-15': () => import('@/views/saas/BillsView.vue').then((m) => m.default),
    'P-OP-16': () => import('@/views/saas/RenewalsView.vue').then((m) => m.default),
    /*
     * P-OP-17 / P-OP-18（渠道新建编辑、号源新建迁移）已无菜单入口和按钮指向，
     * 对应 View 文件已删除；注册表条目保留（80 页冻结清单），由 PagePlaceholder 兜底。
     * 它们依赖的 channel-edit.ts / source-edit.ts 仍被 ChannelListView / SourcesView
     * 与 edit/ 下表单使用，API 层不能删。
     */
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
    /*
     * 数据字典（裁决 2）。复用 P-OP-11 的 pageId —— 它是「平台治理」下的一张配置页，
     * 不是独立需求条目（需求清单里没有单独的 P 编号），单独造一个 pageId
     * 会让「页面清单 vs 需求清单」对不上。
     */
    'p-op-dicts': () => import('@/views/govern/DictsView.vue').then((m) => m.default),
    'p-op-regions': () => import('@/views/govern/RegionsView.vue').then((m) => m.default),
    'p-op-qrcode': () => import('@/views/qrcode/QrcodeView.vue').then((m) => m.default),
    'p-op-whitelabel': () => import('@/views/open/WhitelabelView.vue').then((m) => m.default),
    // 多端菜单配置：复用 P-OP-11 的治理归属，不单独造需求编号
    'p-op-menu-config': () => import('@/views/govern/MenuConfigView.vue').then((m) => m.default),
    'P-OP-29': () => import('@/views/finance/payouts/PayoutView.vue').then((m) => m.default),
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
      icon: 'home',
      items: [
        { key: 'home', label: '首页', path: '/admin/', ready: true },
      ]
    },
    {
      key: 'channel',
      label: '渠道与号源',
      icon: 'channel',
      items: [
        /*
         * 渠道下三级顺序 = 认知递进，不是字母序（需求 §4.2 的表述次序）：
         *   有哪些渠道（列表）→ 能收什么（能力矩阵）→ 什么时候不能收（维护窗口）
         *   → 收回来的码怎么翻译（状态映射）→ 哪些行业不许收（行业类目）
         *   → 渠道与商户的进件映射台账（跨模块汇总，放最后）
         * 维护窗口紧跟能力矩阵：两者共同定义"这个渠道此刻能不能收款"，
         * 分成两处会让人只改一处就以为收了工。
         */
        { key: 'channel-manage', label: '渠道', ready: true, children: [
          { key: 'p-op-01', label: '渠道列表', path: '/admin/channel/list', pageId: 'P-OP-01', permission: 'channel.channel.read', ready: true },
          { key: 'channel-capability', label: '能力矩阵', path: '/admin/channel/capability', pageId: 'P-OP-01', permission: 'channel.capability.read', ready: true },
          { key: 'channel-window', label: '维护窗口', path: '/admin/channel/maintain-window', pageId: 'P-OP-01', permission: 'channel.maintenance.read', ready: true },
          { key: 'channel-statusmap', label: '状态映射', path: '/admin/channel/status-map', pageId: 'P-OP-01', permission: 'channel.statusmap.read', ready: true },
          { key: 'channel-category', label: '行业类目', path: '/admin/channel/category', pageId: 'P-OP-01', permission: 'channel.category.read', ready: true },
          { key: 'p-op-20', label: '渠道进件与映射台账', path: '/admin/channel/mappings', pageId: 'P-OP-20', permission: 'merchant.applyment.read', ready: true }
        ] },
        /*
         * 号源下三级顺序 = 号源从"有"到"能上线"的准入链（§4.12 / §4.13.7）：
         *   号源列表（有哪些）→ 分配视图（额度给谁了）→ 授权令牌与证书（凭证是否有效）
         *   → 接口配置与联调清单（联调过了才能上线）
         * 后两项是上线前置，顺序不可颠倒：没有凭证无从联调，
         * 联调清单不是"文档"，而是号源能否进路由候选集的门。
         */
        { key: 'source-manage', label: '号源与凭证', ready: true, children: [
          { key: 'p-op-12', label: '号源列表', path: '/admin/channel/sources', pageId: 'P-OP-12', permission: 'channel.source.read', ready: true },
          { key: 'p-op-19', label: '号源分配视图', path: '/admin/channel/allocation', pageId: 'P-OP-19', permission: 'channel.source.read', ready: true },
          { key: 'p-op-21', label: '授权令牌与证书台账', path: '/admin/channel/credentials', pageId: 'P-OP-21', permission: 'channel.credential.list', ready: true },
          { key: 'p-op-22', label: '接口配置与联调清单', path: '/admin/channel/integration', pageId: 'P-OP-22', permission: 'channel.param.read', ready: true }
        ] },
      ]
    },
    {
      key: 'sp',
      label: '服务商管理',
      icon: 'sp',
      items: [
        { key: 'p-op-02', label: '服务商管理', path: '/admin/sp', pageId: 'P-OP-02', permission: 'sp.profile.read', ready: true },
        { key: 'p-op-23', label: '费率与分润配置中心', path: '/admin/finance/rates', pageId: 'P-OP-23', permission: 'rate.version.read', ready: true },
      ]
    },
    {
      key: 'mch',
      label: '商户管理',
      icon: 'mch',
      items: [
        { key: 'p-op-03', label: '间连商户', path: '/admin/mch', pageId: 'P-OP-03', permission: 'merchant.profile.read', ready: true },
        { key: 'mch-applyments', label: '进件审核', path: '/admin/mch/applyments', pageId: 'P-OP-03', permission: 'merchant.applyment.read', ready: true },
        { key: 'p-op-25', label: '商户资质台账', path: '/admin/mch/qualifications', pageId: 'P-OP-25', permission: 'merchant.kyc.read', ready: true },
        { key: 'p-op-26', label: '停用作业链', path: '/admin/mch/deactivate', pageId: 'P-OP-26', permission: 'merchant.deactivate.list', ready: true },
      ]
    },
    {
      key: 'dm',
      label: '直连商户',
      icon: 'dm',
      items: [
        { key: 'p-op-04', label: '直连商户', path: '/admin/dm', pageId: 'P-OP-04', permission: 'merchant.direct.read', ready: true },
      ]
    },
    {
      key: 'route',
      label: '路由与流量',
      icon: 'route',
      items: [
        { key: 'p-op-05', label: '路由规则', path: '/admin/route/rules', pageId: 'P-OP-05', permission: 'route.rule.read', ready: true },
        { key: 'route-weights', label: '号源权重', path: '/admin/route/weights', pageId: 'P-OP-05', permission: 'route.weight.read', ready: true },
        { key: 'route-degrades', label: '降级与恢复', path: '/admin/route/degrades', pageId: 'P-OP-05', permission: 'route.degrade.read', ready: true },
        { key: 'route-decision', label: '决策查询', path: '/admin/route/decisions', pageId: 'P-OP-05', permission: 'route.decision.read', ready: true },
      ]
    },
    {
      key: 'trade',
      label: '交易与逆向',
      icon: 'trade',
      items: [
        { key: 'p-op-06', label: '交易流水', path: '/admin/trade/orders', pageId: 'P-OP-06', permission: 'trade.order.page', ready: true },
        { key: 'trade-abnormal', label: '异常池', path: '/admin/trade/abnormal', pageId: 'P-OP-06', permission: 'trade.abnormal.read', ready: true },
      ]
    },
    {
      key: 'finance',
      label: '资金与财务',
      icon: 'finance',
      items: [
        { key: 'fin-settle', label: '结算与划付', ready: true, children: [
          { key: 'p-op-07', label: '结算单', path: '/admin/finance/settlements', pageId: 'P-OP-07', permission: 'finance.settlement.read', ready: true },
          { key: 'p-op-29', label: '划付与账户', path: '/admin/finance/payouts', pageId: 'P-OP-29', permission: 'finance.payout.read', ready: true },
          { key: 'fin-account', label: '账户与流水', path: '/admin/finance/accounts', pageId: 'P-OP-29', permission: 'finance.settlement.balanceread', ready: true }
        ] },
        { key: 'fin-profit', label: '分润与分账', ready: true, children: [
          { key: 'p-op-13', label: '服务商分润', path: '/admin/sp/finance', pageId: 'P-OP-13', permission: 'finance.profit.read', ready: true },
          { key: 'p-op-33', label: '分账', path: '/admin/finance/splits', pageId: 'P-OP-33', permission: 'finance.split.create', ready: true }
        ] },
        { key: 'fin-recon', label: '对账与调账', ready: true, children: [
          { key: 'p-op-30', label: '对账与差异', path: '/admin/finance/recon', pageId: 'P-OP-30', permission: 'finance.recon.read', ready: true },
          { key: 'p-op-32', label: '调账与冲正', path: '/admin/finance/adjustments', pageId: 'P-OP-32', permission: 'finance.adjust.create', ready: true }
        ] },
        { key: 'fin-bill', label: '票据与保证金', ready: true, children: [
          { key: 'p-op-31', label: '发票', path: '/admin/finance/invoices', pageId: 'P-OP-31', permission: 'finance.invoice.read', ready: true },
          { key: 'p-op-34', label: '保证金', path: '/admin/finance/deposits', pageId: 'P-OP-34', permission: 'finance.deposit.read', ready: true }
        ] },
      ]
    },
    {
      key: 'risk',
      label: '风控与合规',
      icon: 'risk',
      items: [
        /*
         * 风控三级顺序 = 一道风险从"识别"到"落地处置"的链路：
         *   规则（拦什么动作）→ 名单（拦谁）→ 巡检与评级（主动发现）
         *   → 处置与报送（确认后动手 + 报监管）→ 司法保全（外部强制，最后）
         * 保全必须最后：它是法院/监管来函驱动的外部动作，
         * 与平台主动处置不是同一条流程，混在中段会让人以为可以先保全后核实。
         */
        { key: 'p-op-08', label: '风控规则', path: '/admin/risk/rules', pageId: 'P-OP-08', permission: 'risk.rule.read', ready: true },
        { key: 'risk-lists', label: '名单库', path: '/admin/risk/lists', pageId: 'P-OP-08', permission: 'risk.list.read', ready: true },
        { key: 'risk-inspections', label: '巡检与评级', path: '/admin/risk/inspections', pageId: 'P-OP-08', permission: 'risk.inspection.read', ready: true },
        { key: 'risk-dispositions', label: '处置与报送', path: '/admin/risk/dispositions', pageId: 'P-OP-08', permission: 'risk.disposition.read', ready: true },
        { key: 'risk-holds', label: '司法保全', path: '/admin/risk/holds', pageId: 'P-OP-08', permission: 'risk.hold.read', ready: true },
      ]
    },
    {
      key: 'open',
      label: '开放与集成',
      icon: 'open',
      items: [
        { key: 'p-op-09', label: '开放应用', path: '/admin/open/apps', pageId: 'P-OP-09', permission: 'open.app.read', ready: true },
        { key: 'open-whitelabel', label: '白标与域名', path: '/admin/open/whitelabel', pageId: 'p-op-whitelabel', permission: 'open.whitelabel.read', ready: true },
      ]
    },
    {
      key: 'saas',
      label: '商业化与增长',
      icon: 'saas',
      items: [
        { key: 'saas-plan', label: '套餐与租户', ready: true, children: [
          { key: 'p-op-10', label: '套餐档位', path: '/admin/saas/plans', pageId: 'P-OP-10', permission: 'saas.plan.read', ready: true },
          { key: 'p-op-14', label: '租户生命周期', path: '/admin/saas/tenants', pageId: 'P-OP-14', permission: 'saas.tenant.page', ready: true }
        ] },
        { key: 'saas-bill', label: '账单与续约', ready: true, children: [
          { key: 'p-op-15', label: '月度账单', path: '/admin/saas/bills', pageId: 'P-OP-15', permission: 'saas.bill.page', ready: true },
          { key: 'p-op-16', label: '续约推进', path: '/admin/saas/renewals', pageId: 'P-OP-16', permission: 'saas.renewal.page', ready: true }
        ] },
      ]
    },
    {
      key: 'govern',
      label: '平台治理',
      icon: 'govern',
      items: [
        { key: 'gov-org', label: '人员与权限', ready: true, children: [
          { key: 'p-op-11', label: '治理总览', path: '/admin/govern', pageId: 'P-OP-11', permission: 'gov.account.read', ready: true },
          { key: 'gov-accounts', label: '账号', path: '/admin/govern/accounts', pageId: 'P-OP-11', permission: 'gov.account.read', ready: true },
          { key: 'gov-users', label: '人员', path: '/admin/govern/users', pageId: 'P-OP-11', permission: 'sys.user.read', ready: true },
          { key: 'gov-depts', label: '部门', path: '/admin/govern/depts', pageId: 'P-OP-11', permission: 'sys.dept.read', ready: true },
          { key: 'gov-posts', label: '岗位', path: '/admin/govern/posts', pageId: 'P-OP-11', permission: 'sys.post.read', ready: true },
          { key: 'gov-roles', label: '角色与权限', path: '/admin/govern/roles', pageId: 'P-OP-11', permission: 'gov.role.read', ready: true },
          { key: 'gov-approvals', label: '审批中心', path: '/admin/govern/approvals', pageId: 'P-OP-11', permission: 'gov.approval.read', ready: true },
          { key: 'gov-actas', label: '代操作', path: '/admin/govern/act-as', pageId: 'P-OP-11', permission: 'gov.actas.apply', ready: true }
        ] },
        { key: 'gov-ops', label: '配置与运维', ready: true, children: [
          { key: 'gov-config', label: '配置与公告', path: '/admin/govern/config', pageId: 'P-OP-11', permission: 'gov.config.read', ready: true },
          { key: 'gov-dicts', label: '数据字典', path: '/admin/govern/dicts', pageId: 'p-op-dicts', permission: 'gov.dict.read', ready: true },
          { key: 'gov-menu-config', label: '多端菜单配置', path: '/admin/govern/menu-config', pageId: 'p-op-menu-config', permission: 'gov.menu.read', ready: true },
          { key: 'gov-regions', label: '地区管理', path: '/admin/govern/regions', pageId: 'p-op-regions', permission: 'gov.region.read', ready: true },
          { key: 'gov-alerts', label: '告警与工单', path: '/admin/govern/alerts', pageId: 'P-OP-11', permission: 'gov.alert.read', ready: true },
          { key: 'p-op-28', label: '任务定义管理', path: '/admin/govern/job-definitions', pageId: 'P-OP-28', permission: 'job.definition.read', ready: true }
        ] },
        { key: 'gov-audit', label: '审计与导出', ready: true, children: [
          { key: 'p-op-27', label: '日志中心', path: '/admin/govern/logs', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-op', label: '操作日志', path: '/admin/govern/logs/op', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-login', label: '登录日志', path: '/admin/govern/logs/login', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-api', label: '接口调用', path: '/admin/govern/logs/api', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-access', label: '访问与鉴权', path: '/admin/govern/logs/access', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-route-decision', label: '路由决策', path: '/admin/govern/logs/route-decision', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-act-as', label: '代为操作', path: '/admin/govern/logs/act-as', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-view-as', label: '视角切换', path: '/admin/govern/logs/view-as', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-export', label: '导出审计', path: '/admin/govern/logs/export', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-channel', label: '渠道交互', path: '/admin/govern/logs/channel', pageId: 'P-OP-27', permission: 'gov.audit.log.channelread', ready: true },
          { key: 'log-callback', label: '回调记录', path: '/admin/govern/logs/callback', pageId: 'P-OP-27', permission: 'gov.audit.log.channelread', ready: true },
          { key: 'log-query', label: '查单记录', path: '/admin/govern/logs/query', pageId: 'P-OP-27', permission: 'gov.audit.log.channelread', ready: true },
          { key: 'log-job', label: '任务执行', path: '/admin/govern/logs/job', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'log-fund', label: '资金操作', path: '/admin/govern/logs/fund', pageId: 'P-OP-27', permission: 'gov.audit.log.search', ready: true },
          { key: 'p-op-24', label: '统一导出中心', path: '/admin/govern/exports', pageId: 'P-OP-24', permission: 'export.task.read', ready: true }
        ] },
      ]
    },
    {
      /*
       * 收款码是独立一级（不挂在渠道/号源下）：
       * 它是面向「线下怎么收钱」的运营入口，与线上渠道配置是两件事；
       * 挂在渠道下会让人以为"改渠道就改了收款码"。
       */
      key: 'qrcode',
      label: '收款码管理',
      icon: 'qrcode',
      items: [
        { key: 'qrcode-list', label: '收款码', ready: true, children: [
          { key: 'p-op-qrcode', label: '全部收款码', path: '/admin/qrcode', pageId: 'p-op-qrcode', permission: 'qrcode.read', ready: true }
        ] }
      ]
    },
  ],
  routes: FROZEN_ROUTES
} satisfies ConsoleAppConfig
