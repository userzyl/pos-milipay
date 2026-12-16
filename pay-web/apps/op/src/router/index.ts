import { createConsoleRouter, type ConsoleRouteConfig } from '@pos-web/access'
import { ForbiddenView, NotFoundView } from '@pos-web/ui'
import { appConfig } from '@/app-config'
import { session } from '@/stores/instance'
import LoginPage from '@/views/LoginPage.vue'
import WorkbenchHomeView from '@/views/WorkbenchHomeView.vue'
import SpOnboardView from '@/views/merchant/SpOnboardView.vue'

/**
 * 端内路由装配（V7 重构）。
 *
 * ## 为什么不再用 `createPageRoutes()` 机械生成
 *
 * 旧实现从 80 页注册表批量生成 52 条**平铺**路由，页面内部再用 `activeTab`
 * 切换 5–10 个功能 —— 一个 URL 承载多个功能。加 `?tab=` 只是把 state 挪进 URL，
 * **页面结构与路由结构都没变**。用户明确要求"重新构成页面逻辑、路由、跳转"，
 * 因此本文件改为**手写路由树**：
 *
 * - 每个功能叶子 = 一条独立路由 + 一个独立组件文件；
 * - `meta.pageId` / `meta.permission` / `meta.title` / `meta.breadcrumb` 逐条显式声明，
 *   面包屑不再靠菜单树反查（拆分后菜单 label 与页面标题会分化）；
 * - 路由数与功能数对齐，可用 `grep -c "path:" router/index.ts` 机检。
 *
 * ## 与 80 页注册表的关系
 *
 * 注册表继续冻结存在，作为 `pageId ↔ permission ↔ api 依赖` 的权威映射被引用，
 * 但不再驱动路由生成。注册表的计数断言不受影响。
 *
 * ## 分批推进
 *
 * 渠道模块已拆为 5 个独立页面；其余模块拆分过程中逐步加入 `splitRoutes`，
 * 未拆的继续走注册表路由，保证任何时刻都可启动、可点测（避免"一次改 50 个文件
 * 导致无法逐页验证"）。
 */

/** 已拆分模块的手写路由（每条 = 一个独立页面）。 */
const splitRoutes: readonly ConsoleRouteConfig[] = [
  /* ── 渠道与号源 · 渠道（5 个独立页面） ─────────────────────── */
  {
    path: '/admin/channel/list',
    name: 'channel-list',
    component: () => import('@/views/channel/list/ChannelListView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-01',
      permission: 'channel.channel.read',
      title: '渠道列表',
      breadcrumb: ['渠道与号源', '渠道', '渠道列表']
    }
  },
  {
    path: '/admin/channel/capability',
    name: 'channel-capability',
    component: () =>
      import('@/views/channel/capability/ChannelCapabilityView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-01',
      permission: 'channel.capability.read',
      title: '能力矩阵',
      breadcrumb: ['渠道与号源', '渠道', '能力矩阵']
    }
  },
  {
    path: '/admin/channel/category',
    name: 'channel-category',
    component: () =>
      import('@/views/channel/category/ChannelCategoryView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-01',
      permission: 'channel.category.read',
      title: '行业类目',
      breadcrumb: ['渠道与号源', '渠道', '行业类目']
    }
  },
  {
    path: '/admin/channel/status-map',
    name: 'channel-status-map',
    component: () =>
      import('@/views/channel/statusmap/ChannelStatusMapView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-01',
      permission: 'channel.statusmap.read',
      title: '状态映射',
      breadcrumb: ['渠道与号源', '渠道', '状态映射']
    }
  },
  {
    path: '/admin/channel/maintain-window',
    name: 'channel-maintain-window',
    component: () =>
      import('@/views/channel/window/ChannelMaintenanceView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-01',
      permission: 'channel.maintenance.read',
      title: '维护窗口',
      breadcrumb: ['渠道与号源', '渠道', '维护窗口']
    }
  }
,
  /* ── 路由与流量（4 个独立页面，各自权限码） ─────────────────── */
  {
    path: '/admin/route/rules',
    name: 'route-rules',
    component: () => import('@/views/route/rules/RouteRuleListView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-05',
      permission: 'route.rule.read',
      title: '路由规则',
      breadcrumb: ['路由与流量', '路由规则', '规则列表']
    }
  },
  {
    path: '/admin/route/weights',
    name: 'route-weights',
    component: () => import('@/views/route/weights/RouteWeightView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-05',
      permission: 'route.weight.read',
      title: '号源权重',
      breadcrumb: ['路由与流量', '路由规则', '号源权重']
    }
  },
  {
    path: '/admin/route/degrades',
    name: 'route-degrades',
    component: () => import('@/views/route/degrades/RouteDegradeView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-05',
      permission: 'route.degrade.read',
      title: '降级与恢复',
      breadcrumb: ['路由与流量', '路由规则', '降级与恢复']
    }
  },
  {
    path: '/admin/route/decisions',
    name: 'route-decision',
    component: () =>
      import('@/views/route/decision/RouteDecisionView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-05',
      permission: 'route.decision.read',
      title: '决策查询',
      breadcrumb: ['路由与流量', '路由规则', '决策查询']
    }
  },

  /* ── 风控与合规（5 个独立页面，各自权限码） ─────────────────── */
  {
    path: '/admin/risk/rules',
    name: 'risk-rules',
    component: () => import('@/views/risk/rules/RiskRuleListView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-08',
      permission: 'risk.rule.read',
      title: '风控规则',
      breadcrumb: ['风控与合规', '风控规则', '规则列表']
    }
  },
  {
    path: '/admin/risk/lists',
    name: 'risk-lists',
    component: () => import('@/views/risk/lists/RiskListsView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-08',
      permission: 'risk.list.read',
      title: '名单库',
      breadcrumb: ['风控与合规', '风险名单', '名单库']
    }
  },
  {
    path: '/admin/risk/inspections',
    name: 'risk-inspections',
    component: () =>
      import('@/views/risk/inspections/RiskInspectionView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-08',
      permission: 'risk.inspection.read',
      title: '巡检与评级',
      breadcrumb: ['风控与合规', '风险名单', '巡检与评级']
    }
  },
  {
    path: '/admin/risk/dispositions',
    name: 'risk-dispositions',
    component: () =>
      import('@/views/risk/dispositions/RiskDispositionView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-08',
      permission: 'risk.disposition.read',
      title: '处置与报送',
      breadcrumb: ['风控与合规', '风险处置', '处置与报送']
    }
  },
  {
    path: '/admin/risk/holds',
    name: 'risk-holds',
    component: () => import('@/views/risk/holds/RiskHoldView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-08',
      permission: 'risk.hold.read',
      title: '司法保全',
      breadcrumb: ['风控与合规', '风险处置', '司法保全']
    }
  },

  /* ── 交易与逆向 · 异常池 ─────────────────────────────────── */
  {
    path: '/admin/trade/abnormal',
    name: 'trade-abnormal',
    component: () => import('@/views/trade/abnormal/AbnormalPoolView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-06',
      permission: 'trade.abnormal.read',
      title: '异常池',
      breadcrumb: ['交易与逆向', '交易流水', '异常池']
    }
  },

  /* ── 商户管理 · 进件审核 ─────────────────────────────────── */
  {
    path: '/admin/mch/applyments',
    name: 'mch-applyments',
    component: () =>
      import('@/views/merchant/applyments/ApplymentsView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-03',
      permission: 'merchant.applyment.read',
      title: '进件审核',
      breadcrumb: ['商户管理', '间连商户', '进件审核']
    }
  },

/* ── 资金与财务 · 划付与账户（2 个独立页面） ─────────────────── */
  {
    path: '/admin/finance/payouts',
    name: 'finance-payouts',
    component: () => import('@/views/finance/payouts/PayoutView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-29',
      permission: 'finance.payout.read',
      title: '划付指令',
      breadcrumb: ['资金与财务', '结算与划付', '划付指令']
    }
  },
  {
    path: '/admin/finance/accounts',
    name: 'finance-accounts',
    component: () =>
      import('@/views/finance/accounts/AccountsFlowView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-29',
      permission: 'finance.settlement.balanceread',
      title: '账户与流水',
      breadcrumb: ['资金与财务', '结算与划付', '账户与流水']
    }
  },

  /* ── 白标与域名 · 开放与集成 ─────────────────────────────────── */
  {
    path: '/admin/open/whitelabel',
    name: 'open-whitelabel',
    component: () => import('@/views/open/WhitelabelView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'p-op-whitelabel',
      permission: 'open.whitelabel.read',
      title: '白标与域名',
      breadcrumb: ['开放与集成', '白标与域名']
    }
  },

  /* ── 收款码管理 · 独立一级 ───────────────────────────────────── */
  {
    path: '/admin/qrcode',
    name: 'qrcode-list',
    component: () => import('@/views/qrcode/QrcodeView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'p-op-qrcode',
      permission: 'qrcode.read',
      title: '收款码管理',
      breadcrumb: ['收款码管理', '收款码', '全部收款码']
    }
  },

  /* ── 地区管理 · 平台治理 → 权限与配置 ─────────────────────────── */
  {
    path: '/admin/govern/regions',
    name: 'govern-regions',
    component: () => import('@/views/govern/RegionsView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'p-op-regions',
      permission: 'gov.region.read',
      title: '地区管理',
      breadcrumb: ['平台治理', '配置与运维', '地区管理']
    }
  },

  /* ── 数据字典 · 平台治理 → 配置与运维 ─────────────────────────── */
  {
    path: '/admin/govern/dicts',
    name: 'govern-dicts',
    component: () => import('@/views/govern/DictsView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'p-op-dicts',
      permission: 'gov.dict.read',
      title: '数据字典',
      breadcrumb: ['平台治理', '配置与运维', '数据字典']
    }
  },

  /* ── 多端菜单配置 · 平台治理 → 配置与运维 ─────────────────────── */
  {
    path: '/admin/govern/menu-config',
    name: 'govern-menu-config',
    component: () => import('@/views/govern/MenuConfigView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'p-op-menu-config',
      permission: 'gov.menu.read',
      title: '多端菜单配置',
      breadcrumb: ['平台治理', '配置与运维', '多端菜单配置']
    }
  },

  /* ── 日志中心 · 13 类日志各自独立成页 ───────────────────────── */
  {
    path: '/admin/govern/logs/op',
    name: 'logs-op',
    component: () =>
      import('@/views/govern/logs/op/OpLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '操作日志',
      breadcrumb: ['平台治理', '审计与导出', '操作日志']
    }
  },
  {
    path: '/admin/govern/logs/login',
    name: 'logs-login',
    component: () =>
      import('@/views/govern/logs/login/LoginLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '登录日志',
      breadcrumb: ['平台治理', '审计与导出', '登录日志']
    }
  },
  {
    path: '/admin/govern/logs/api',
    name: 'logs-api',
    component: () =>
      import('@/views/govern/logs/api/ApiLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '接口调用',
      breadcrumb: ['平台治理', '审计与导出', '接口调用']
    }
  },
  {
    path: '/admin/govern/logs/access',
    name: 'logs-access',
    component: () =>
      import('@/views/govern/logs/access/AccessLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '访问与鉴权',
      breadcrumb: ['平台治理', '审计与导出', '访问与鉴权']
    }
  },
  {
    path: '/admin/govern/logs/route-decision',
    name: 'logs-route-decision',
    component: () =>
      import('@/views/govern/logs/route-decision/RouteDecisionLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '路由决策',
      breadcrumb: ['平台治理', '审计与导出', '路由决策']
    }
  },
  {
    path: '/admin/govern/logs/act-as',
    name: 'logs-act-as',
    component: () =>
      import('@/views/govern/logs/act-as/ActAsLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '代为操作',
      breadcrumb: ['平台治理', '审计与导出', '代为操作']
    }
  },
  {
    path: '/admin/govern/logs/view-as',
    name: 'logs-view-as',
    component: () =>
      import('@/views/govern/logs/view-as/ViewAsLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '视角切换',
      breadcrumb: ['平台治理', '审计与导出', '视角切换']
    }
  },
  {
    path: '/admin/govern/logs/export',
    name: 'logs-export',
    component: () =>
      import('@/views/govern/logs/export/ExportLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '导出审计',
      breadcrumb: ['平台治理', '审计与导出', '导出审计']
    }
  },
  {
    path: '/admin/govern/logs/channel',
    name: 'logs-channel',
    component: () =>
      import('@/views/govern/logs/channel/ChannelLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.channelread',
      title: '渠道交互',
      breadcrumb: ['平台治理', '审计与导出', '渠道交互']
    }
  },
  {
    path: '/admin/govern/logs/callback',
    name: 'logs-callback',
    component: () =>
      import('@/views/govern/logs/callback/CallbackLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.channelread',
      title: '回调记录',
      breadcrumb: ['平台治理', '审计与导出', '回调记录']
    }
  },
  {
    path: '/admin/govern/logs/query',
    name: 'logs-query',
    component: () =>
      import('@/views/govern/logs/query/QueryLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.channelread',
      title: '查单记录',
      breadcrumb: ['平台治理', '审计与导出', '查单记录']
    }
  },
  {
    path: '/admin/govern/logs/job',
    name: 'logs-job',
    component: () =>
      import('@/views/govern/logs/job/JobLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '任务执行',
      breadcrumb: ['平台治理', '审计与导出', '任务执行']
    }
  },
  {
    path: '/admin/govern/logs/fund',
    name: 'logs-fund',
    component: () =>
      import('@/views/govern/logs/fund/FundLogView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-27',
      permission: 'gov.audit.log.search',
      title: '资金操作',
      breadcrumb: ['平台治理', '审计与导出', '资金操作']
    }
  },

/* ── 平台治理 · 账号与组织（4 个独立页面，各自权限码） ───────── */
  {
    path: '/admin/govern/accounts',
    name: 'govern-accounts',
    component: () =>
      import('@/views/govern/accounts/pages/AccountsView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'gov.account.read',
      title: '账号',
      breadcrumb: ['平台治理', '人员与权限', '账号']
    }
  },
  {
    path: '/admin/govern/users',
    name: 'govern-users',
    component: () => import('@/views/govern/user-org/pages/UserOrgView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'sys.user.read',
      title: '人员',
      breadcrumb: ['平台治理', '人员与权限', '人员']
    }
  },
  {
    path: '/admin/govern/depts',
    name: 'govern-depts',
    component: () => import('@/views/govern/dept/pages/DeptView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'sys.dept.read',
      title: '部门',
      breadcrumb: ['平台治理', '人员与权限', '部门']
    }
  },
  {
    path: '/admin/govern/posts',
    name: 'govern-posts',
    component: () => import('@/views/govern/post/pages/PostView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'sys.post.read',
      title: '岗位',
      breadcrumb: ['平台治理', '人员与权限', '岗位']
    }
  },

  /* ── 平台治理（5 个拆出的独立页面 + 本体仍是 GovernView） ─────── */
  {
    path: '/admin/govern/roles',
    name: 'govern-roles',
    component: () => import('@/views/govern/roles/pages/RolesView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'gov.role.read',
      title: '角色与权限',
      breadcrumb: ['平台治理', '人员与权限', '角色与权限']
    }
  },
  {
    path: '/admin/govern/approvals',
    name: 'govern-approvals',
    component: () => import('@/views/govern/approvals/pages/ApprovalsView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'gov.approval.read',
      title: '审批中心',
      breadcrumb: ['平台治理', '人员与权限', '审批中心']
    }
  },
  {
    path: '/admin/govern/act-as',
    name: 'govern-act-as',
    component: () => import('@/views/govern/act-as/pages/ActAsView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'gov.actas.apply',
      title: '代操作',
      breadcrumb: ['平台治理', '人员与权限', '代操作']
    }
  },
  {
    path: '/admin/govern/config',
    name: 'govern-config',
    component: () => import('@/views/govern/config/pages/GovernConfigView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'gov.config.read',
      title: '配置与公告',
      breadcrumb: ['平台治理', '配置与运维', '配置与公告']
    }
  },
  {
    path: '/admin/govern/alerts',
    name: 'govern-alerts',
    component: () => import('@/views/govern/alerts/pages/GovernAlertView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-11',
      permission: 'gov.alert.read',
      title: '告警与工单',
      breadcrumb: ['平台治理', '配置与运维', '告警与工单']
    }
  }
]

/**
 * 旧路径兼容。
 *
 * `/admin/channel/channels` 是重构前渠道中心的主入口，多页签持久化、
 * 外部书签、工单里都可能留着它。**不能删**，映射到新列表页。
 * 注意：这里用同一组件而不是 `redirect`，因为 `ConsoleRouteConfig` 不支持 redirect，
 * 且 URL 归一化交给 `resolveCrumbs`——`meta.breadcrumb` 已给出正确层级。
 */
const legacyRoutes: readonly ConsoleRouteConfig[] = [
  {
    path: '/admin/channel/channels',
    name: 'channel-legacy',
    component: () => import('@/views/channel/list/ChannelListView.vue').then((m) => m.default),
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-01',
      permission: 'channel.channel.read',
      title: '渠道列表',
      breadcrumb: ['渠道与号源', '渠道', '渠道列表']
    }
  }
]

/**
 * 端内附加路由（不属于任何模块注册表）。
 *
 * `/admin/sp/onboard` 是 P-OP-02 的写操作补全，无独立注册表编号（注册表已冻结 80 页）；
 * 补 `meta.pageId: 'P-OP-02'` 让它满足"每条业务路由必须带 pageId"（`route-guard.ts`），
 * 归属到所补齐的页面而不是留空。
 */
const extraRoutes: readonly ConsoleRouteConfig[] = [
  {
    path: '/admin/sp/onboard',
    name: 'sp-onboard',
    component: SpOnboardView,
    meta: {
      requiresAuth: true,
      pageId: 'P-OP-02',
      permission: 'sp.profile.create',
      title: '服务商入驻',
      breadcrumb: ['服务商管理', '服务商管理', '服务商入驻']
    }
  }
]

export function createAppRouter() {
  return createConsoleRouter({
    config: appConfig,
    auth: session().auth,
    // 手写路由 + 旧路径兼容 + 尚未拆分模块（注册表生成）
    routes: [...splitRoutes, ...legacyRoutes, ...appConfig.routes],
    extraRoutes,
    components: {
      login: LoginPage,
      workbench: WorkbenchHomeView,
      forbidden: ForbiddenView,
      notFound: NotFoundView
    }
  })
}

/** 已拆分出的独立页面路由（供拆页进度机检）。 */
export const SPLIT_ROUTES = splitRoutes
