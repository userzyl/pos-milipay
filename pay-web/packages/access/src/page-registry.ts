import { defineAsyncComponent, type Component } from 'vue'
import type { ConsoleRouteConfig } from './app-config'

/**
 * 43 页编译期注册表（P3-05 冻结，2026-12-06）。
 *
 * 唯一来源：`docs/openapi/openapi-v1.json` 的 x-permission-code + 平台库 permission_code。
 * 08/清单中的旧码不删除，统一在 `p3-05-freeze.md` 登记 supersede 与新旧映射。
 * 页面组件由端注入；本文件不 import UI，保持 access 不依赖表现层。
 */

export type PageEnd = 'op' | 'sp' | 'mch' | 'dm'

export interface PageApiDependency {
  readonly method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  readonly path: string
  readonly permission: string
}

export interface PageRegistryEntry {
  readonly pageId: string
  readonly title: string
  readonly end: PageEnd
  readonly path: string
  /** 页面列表/详情的主权限码；动作码在 apis 中逐条登记。 */
  readonly permission: string
  readonly apis: readonly PageApiDependency[]
  /** 已确认但 OpenAPI 尚未提供的页面能力；不臆造路径。 */
  readonly gaps: readonly string[]
  readonly notes?: string
  /**
   * 归档页：注册数据保留（路径/权限码不变，供审计与历史追溯），但不参与路由生成。
   * 消费方（pagesForEnd / createPageRoutes）必须跳过，避免生成"可点击但不可用"的入口。
   * 收银台 5 页（用户指示不做，已归档）与 P-MC-16（注册但无组件）使用此标记。
   */
  readonly archived?: true
}

export const PAGE_REGISTRY = [
  {
    pageId: 'P-OP-01',
    title: '渠道列表',
    end: 'op',
    path: '/admin/channel/channels',
    permission: 'channel.channel.read',
    apis: [
      { method: 'GET', path: '/v1/admin/channel/list', permission: 'channel.channel.read' },
      { method: 'GET', path: '/v1/admin/channel/detail', permission: 'channel.channel.detail' },
      { method: 'POST', path: '/v1/admin/channel/status', permission: 'channel.channel.status' },
      {
        method: 'GET',
        path: '/v1/admin/channel/capabilities',
        permission: 'channel.capability.read'
      },
      {
        method: 'POST',
        path: '/v1/admin/channel/capability',
        permission: 'channel.capability.write'
      },
      { method: 'GET', path: '/v1/admin/channel/categories', permission: 'channel.category.read' },
      { method: 'POST', path: '/v1/admin/channel/category', permission: 'channel.category.write' },
      {
        method: 'GET',
        path: '/v1/admin/channel/status-map',
        permission: 'channel.statusmap.read'
      },
      { method: 'POST', path: '/v1/admin/channel/status-map', permission: 'channel.config.write' },
      {
        method: 'GET',
        path: '/v1/admin/channel/maintain-window',
        permission: 'channel.maintenance.read'
      },
      {
        method: 'POST',
        path: '/v1/admin/channel/maintain-window',
        permission: 'channel.maintenance.write'
      }
    ],
    gaps: ['通道商列表', '成本版本差异比对', '迁移换绑'],
    notes:
      '08 §11.1 写 channel.source.read；实际渠道列表为 channel.channel.read，source.read 归 P-OP-12'
  },
  {
    pageId: 'P-OP-02',
    title: '服务商管理',
    end: 'op',
    path: '/admin/sp',
    permission: 'sp.profile.read',
    apis: [
      { method: 'GET', path: '/v1/admin/sp', permission: 'sp.profile.read' },
      { method: 'GET', path: '/v1/admin/sp/detail', permission: 'sp.profile.detail' },
      { method: 'POST', path: '/v1/admin/sp/review', permission: 'sp.profile.review' }
    ],
    gaps: ['合同', '保证金', '结算账户', '分润规则']
  },
  {
    pageId: 'P-OP-03',
    title: '商户管理',
    end: 'op',
    path: '/admin/mch',
    permission: 'merchant.profile.read',
    apis: [
      { method: 'GET', path: '/v1/admin/mch/list', permission: 'merchant.profile.read' },
      { method: 'GET', path: '/v1/admin/mch/detail', permission: 'merchant.profile.detail' },
      { method: 'POST', path: '/v1/admin/mch/review', permission: 'merchant.profile.review' },
      { method: 'POST', path: '/v1/admin/mch/apply/advance', permission: 'merchant.apply.review' },
      { method: 'GET', path: '/v1/admin/mch/applyments', permission: 'merchant.applyment.read' }
    ],
    gaps: []
  },
  {
    pageId: 'P-OP-04',
    title: '直连商户',
    end: 'op',
    path: '/admin/dm',
    permission: 'merchant.direct.read',
    apis: [
      { method: 'GET', path: '/v1/admin/dm', permission: 'merchant.direct.read' },
      { method: 'GET', path: '/v1/admin/dm/detail', permission: 'merchant.direct.detail' },
      { method: 'POST', path: '/v1/admin/dm/export', permission: 'merchant.direct.export' }
    ],
    gaps: [],
    notes:
      '08 §11.1/清单写 merchant.profile.read；实际直连列表为 merchant.direct.read，profile.read 归 P-OP-03'
  },
  {
    pageId: 'P-OP-05',
    title: '路由规则',
    end: 'op',
    path: '/admin/route/rules',
    permission: 'route.rule.read',
    apis: [
      { method: 'GET', path: '/v1/admin/route/rules', permission: 'route.rule.read' },
      { method: 'GET', path: '/v1/admin/route/rules/detail', permission: 'route.rule.detail' },
      { method: 'POST', path: '/v1/admin/route/rule', permission: 'route.rule.write' },
      { method: 'POST', path: '/v1/admin/route/decide', permission: 'route.decision.read' },
      { method: 'POST', path: '/v1/admin/route/rules/status', permission: 'route.rule.status' },
      { method: 'GET', path: '/v1/admin/route/weights', permission: 'route.weight.read' },
      { method: 'POST', path: '/v1/admin/route/weight', permission: 'route.weight.write' },
      { method: 'GET', path: '/v1/admin/route/degrades', permission: 'route.degrade.read' },
      { method: 'POST', path: '/v1/admin/route/degrade', permission: 'route.degrade.write' },
      { method: 'POST', path: '/v1/admin/route/recover', permission: 'route.recover.write' }
    ],
    gaps: [],
    notes:
      '08 §11.1 写 route.decision.read；实际列表为 route.rule.read，decision 仅作决策查询动作码'
  },
  {
    pageId: 'P-OP-06',
    title: '交易流水',
    end: 'op',
    path: '/admin/trade/orders',
    permission: 'trade.order.page',
    apis: [
      { method: 'GET', path: '/v1/admin/trade/orders', permission: 'trade.order.page' },
      { method: 'GET', path: '/v1/admin/trade/orders/detail', permission: 'trade.order.detail' },
      { method: 'POST', path: '/v1/admin/trade/orders/close', permission: 'trade.order.close' },
      {
        method: 'GET',
        path: '/v1/admin/trade/abnormals',
        permission: 'trade.abnormal.read'
      },
      {
        method: 'POST',
        path: '/v1/admin/trade/abnormal/close',
        permission: 'trade.abnormal.write'
      }
    ],
    gaps: ['补单任务'],
    notes: '08 §11.1/清单写 trade.order.read；实际列表为 trade.order.page'
  },
  {
    pageId: 'P-OP-07',
    title: '结算单',
    end: 'op',
    path: '/admin/finance/settlements',
    permission: 'finance.settlement.read',
    apis: [
      { method: 'GET', path: '/v1/admin/settle/orders', permission: 'finance.settlement.read' },
      {
        method: 'GET',
        path: '/v1/admin/settle/orders/detail',
        permission: 'finance.settlement.detail'
      },
      {
        method: 'POST',
        path: '/v1/admin/settle/orders/confirm',
        permission: 'finance.settlement.confirm'
      }
    ],
    gaps: [],
    notes:
      '需求 §10.3。仅结算单本体；划付/对账/发票/调账/分账/保证金已按独立权限码拆为 P-OP-29..34（见 docs/ux/财务页签拆分落地单）'
  },
  {
    pageId: 'P-OP-08',
    title: '风控规则',
    end: 'op',
    path: '/admin/risk/rules',
    permission: 'risk.rule.read',
    apis: [
      { method: 'GET', path: '/v1/admin/risk/rules', permission: 'risk.rule.read' },
      { method: 'GET', path: '/v1/admin/risk/rules/detail', permission: 'risk.rule.detail' },
      { method: 'POST', path: '/v1/admin/risk/rule', permission: 'risk.rule.update' }
    ],
    gaps: ['数据分级与留存', '销毁审批']
  },
  {
    pageId: 'P-OP-09',
    title: '开放应用',
    end: 'op',
    path: '/admin/open/apps',
    permission: 'open.app.read',
    apis: [
      { method: 'GET', path: '/v1/admin/open/apps', permission: 'open.app.read' },
      { method: 'GET', path: '/v1/admin/open/apps/detail', permission: 'open.app.detail' },
      { method: 'POST', path: '/v1/admin/open/apps/status', permission: 'open.app.status' }
    ],
    gaps: ['密钥轮换', 'Webhook 配置', '限流配额', '沙箱调试台', 'SDK'],
    notes:
      '08 §11.1 写 gov.config.read；实际开放应用为 open.app.read，gov.config.read 归 P-OP-11 配置中心'
  },
  {
    pageId: 'P-OP-10',
    title: '套餐档位',
    end: 'op',
    path: '/admin/saas/plans',
    permission: 'saas.plan.read',
    apis: [
      { method: 'GET', path: '/v1/admin/govern/plans', permission: 'saas.plan.read' },
      { method: 'GET', path: '/v1/admin/govern/plans/detail', permission: 'saas.plan.detail' },
      { method: 'POST', path: '/v1/admin/govern/plans', permission: 'saas.plan.write' }
    ],
    gaps: []
  },
  {
    pageId: 'P-OP-11',
    title: '平台治理',
    end: 'op',
    path: '/admin/govern',
    permission: 'gov.account.read',
    apis: [
      { method: 'GET', path: '/v1/admin/govern/accounts', permission: 'gov.account.read' },
      { method: 'GET', path: '/v1/admin/govern/roles', permission: 'gov.role.read' },
      { method: 'GET', path: '/v1/admin/govern/approvals', permission: 'gov.approval.read' },
      {
        method: 'POST',
        path: '/v1/admin/govern/approvals/decide',
        permission: 'gov.approval.write'
      }
    ],
    gaps: ['角色写', '数据域配置', '审计日志', '字典', '公告', '演练'],
    notes: '08 §11.1 写 gov.config.read；实际账号列表为 gov.account.read，configs 仍为独立读权限'
  },
  {
    pageId: 'P-OP-12',
    title: '号源列表',
    end: 'op',
    path: '/admin/channel/sources',
    permission: 'channel.source.read',
    apis: [
      { method: 'GET', path: '/v1/admin/source/list', permission: 'channel.source.read' },
      { method: 'GET', path: '/v1/admin/source/detail', permission: 'channel.source.detail' },
      { method: 'POST', path: '/v1/admin/source/status', permission: 'channel.account.online' }
    ],
    gaps: []
  },
  {
    pageId: 'P-OP-13',
    title: '服务商分润',
    end: 'op',
    path: '/admin/sp/finance',
    permission: 'finance.profit.read',
    apis: [
      { method: 'GET', path: '/v1/admin/settle/profits', permission: 'finance.profit.read' },
      {
        method: 'GET',
        path: '/v1/admin/settle/profits/detail',
        permission: 'finance.profit.detail'
      },
      { method: 'POST', path: '/v1/admin/settle/profit/bill', permission: 'finance.profit.bill' },
      {
        method: 'POST',
        path: '/v1/admin/settle/profit/confirm',
        permission: 'finance.profit.write'
      }
    ],
    gaps: []
  },
  {
    pageId: 'P-OP-14',
    title: '租户生命周期',
    end: 'op',
    path: '/admin/saas/tenants',
    permission: 'saas.tenant.page',
    apis: [
      { method: 'GET', path: '/v1/admin/govern/tenants', permission: 'saas.tenant.page' },
      { method: 'GET', path: '/v1/admin/govern/tenants/detail', permission: 'saas.tenant.detail' },
      { method: 'POST', path: '/v1/admin/govern/tenants/close', permission: 'saas.tenant.close' }
    ],
    gaps: [],
    notes: '08/清单写 saas.tenant.read；实际列表为 saas.tenant.page，read 用于权益查询'
  },
  {
    pageId: 'P-OP-15',
    title: '月度账单',
    end: 'op',
    path: '/admin/saas/bills',
    permission: 'saas.bill.page',
    apis: [
      { method: 'GET', path: '/v1/admin/govern/saas/bills', permission: 'saas.bill.page' },
      {
        method: 'GET',
        path: '/v1/admin/govern/saas/bills/detail',
        permission: 'saas.bill.detail'
      },
      { method: 'POST', path: '/v1/admin/govern/saas/bill/paid', permission: 'saas.bill.paid' }
    ],
    gaps: [],
    notes: '清单写 saas.bill.read；实际列表为 saas.bill.page'
  },
  {
    pageId: 'P-OP-16',
    title: '续约推进',
    end: 'op',
    path: '/admin/saas/renewals',
    permission: 'saas.renewal.page',
    apis: [
      { method: 'GET', path: '/v1/admin/govern/saas/renewals', permission: 'saas.renewal.page' },
      {
        method: 'GET',
        path: '/v1/admin/govern/saas/renewals/detail',
        permission: 'saas.renewal.detail'
      }
    ],
    gaps: ['续约推进', '续约登记'],
    notes: '清单写 saas.renewal.read；实际列表为 saas.renewal.page；写动作无接口'
  },
  {
    pageId: 'P-SP-01',
    title: '服务商首页',
    end: 'sp',
    path: '/partner/home',
    permission: 'sp.home.read',
    apis: [{ method: 'GET', path: '/v1/partner/home', permission: 'sp.home.read' }],
    gaps: [],
    notes: '清单写“首页读权限”；冻结为 sp.home.read'
  },
  {
    pageId: 'P-SP-02',
    title: '名下商户',
    end: 'sp',
    path: '/partner/merchants',
    permission: 'sp.merchant.read',
    apis: [
      { method: 'GET', path: '/v1/partner/merchants', permission: 'sp.merchant.read' },
      { method: 'GET', path: '/v1/partner/merchants/detail', permission: 'sp.merchant.detail' },
      { method: 'POST', path: '/v1/partner/merchants/apply', permission: 'sp.merchant.apply' },
      { method: 'POST', path: '/v1/partner/merchants/review', permission: 'sp.merchant.review' },
      { method: 'POST', path: '/v1/partner/merchants/change', permission: 'sp.merchant.change' }
    ],
    gaps: [],
    notes: '清单写 merchant.profile.read/write；服务商端实际为 sp.merchant.*'
  },
  {
    pageId: 'P-SP-03',
    title: '我的号源',
    end: 'sp',
    path: '/partner/sources',
    permission: 'sp.source.read',
    apis: [
      { method: 'GET', path: '/v1/partner/sources', permission: 'sp.source.read' },
      { method: 'GET', path: '/v1/partner/sources/detail', permission: 'sp.source.detail' }
    ],
    gaps: [],
    notes: '清单写 channel.source.read（自归属）；服务商端实际为 sp.source.read'
  },
  {
    pageId: 'P-SP-04',
    title: '路由可见范围',
    end: 'sp',
    path: '/partner/route-view',
    permission: 'sp.route.view',
    apis: [{ method: 'POST', path: '/v1/partner/route-view', permission: 'sp.route.view' }],
    gaps: [],
    notes: '清单写 route.decision.read（自归属）；实际为 sp.route.view'
  },
  {
    pageId: 'P-SP-05',
    title: '代理与推广员',
    end: 'sp',
    path: '/partner/agents',
    permission: 'sp.agent.read',
    apis: [
      { method: 'GET', path: '/v1/partner/agents', permission: 'sp.agent.read' },
      { method: 'POST', path: '/v1/partner/agents', permission: 'sp.agent.create' },
      { method: 'POST', path: '/v1/partner/agents/status', permission: 'sp.agent.status' },
      { method: 'GET', path: '/v1/partner/promoters', permission: 'sp.promoter.read' },
      { method: 'POST', path: '/v1/partner/promoters', permission: 'sp.promoter.create' },
      {
        method: 'POST',
        path: '/v1/partner/promoters/status',
        permission: 'sp.promoter.status'
      },
      {
        method: 'GET',
        path: '/v1/partner/promoters/relations',
        permission: 'sp.promoter.relation.read'
      }
    ],
    gaps: [],
    notes: '清单写 merchant.agent.write；实际拆为 sp.agent.create/status 与 sp.promoter.*'
  },
  {
    pageId: 'P-SP-06',
    title: '分润账单',
    end: 'sp',
    path: '/partner/profit',
    permission: 'sp.profit.read',
    apis: [
      { method: 'GET', path: '/v1/partner/profits', permission: 'sp.profit.read' },
      { method: 'GET', path: '/v1/partner/profits/detail', permission: 'sp.profit.detail' }
    ],
    gaps: ['分润单下载'],
    notes: '清单写 finance.profit.read（自归属）；实际为 sp.profit.read'
  },
  {
    pageId: 'P-SP-07',
    title: '结算单',
    end: 'sp',
    path: '/partner/settlements',
    permission: 'sp.settlement.read',
    apis: [
      { method: 'GET', path: '/v1/partner/settlements', permission: 'sp.settlement.read' },
      { method: 'GET', path: '/v1/partner/settlements/detail', permission: 'sp.settlement.detail' }
    ],
    gaps: ['结算单下载'],
    notes: '清单写 finance.settlement.read；实际为 sp.settlement.read'
  },
  {
    pageId: 'P-SP-08',
    title: '发票',
    end: 'sp',
    path: '/partner/invoices',
    permission: 'sp.invoice.read',
    apis: [
      { method: 'GET', path: '/v1/partner/invoices', permission: 'sp.invoice.read' },
      { method: 'POST', path: '/v1/partner/invoices', permission: 'sp.invoice.apply' },
      { method: 'GET', path: '/v1/partner/invoices/detail', permission: 'sp.invoice.detail' }
    ],
    gaps: [],
    notes: '清单写 finance.invoice.write；服务商端实际为 sp.invoice.read/apply'
  },
  {
    pageId: 'P-SP-09',
    title: '工单',
    end: 'sp',
    path: '/partner/tickets',
    permission: 'sp.ticket.read',
    apis: [
      { method: 'GET', path: '/v1/partner/tickets', permission: 'sp.ticket.read' },
      { method: 'GET', path: '/v1/partner/tickets/detail', permission: 'sp.ticket.detail' },
      { method: 'POST', path: '/v1/partner/tickets', permission: 'sp.ticket.create' },
      { method: 'POST', path: '/v1/partner/tickets/reply', permission: 'sp.ticket.reply' }
    ],
    gaps: [],
    notes: '清单写 ticket.write；服务商端实际为 sp.ticket.create/reply'
  },
  {
    pageId: 'P-SP-10',
    title: '服务商资料',
    end: 'sp',
    path: '/partner/profile',
    permission: 'sp.profile.self.read',
    apis: [
      { method: 'GET', path: '/v1/partner/profile', permission: 'sp.profile.self.read' },
      { method: 'POST', path: '/v1/partner/profile', permission: 'sp.profile.update' },
      { method: 'POST', path: '/v1/partner/profile/submit', permission: 'sp.profile.submit' }
    ],
    gaps: [],
    notes: '清单写 sp.profile.write；实际拆为 sp.profile.update/submit'
  },
  {
    pageId: 'P-MC-01',
    title: '商户首页',
    end: 'mch',
    path: '/mch/home',
    permission: 'mch.home.read',
    apis: [{ method: 'GET', path: '/v1/mch/home', permission: 'mch.home.read' }],
    gaps: [],
    notes: '清单写“首页读权限”；冻结为 mch.home.read'
  },
  {
    pageId: 'P-MC-02',
    title: '交易查询',
    end: 'mch',
    path: '/mch/trades',
    permission: 'mch.trade.read',
    apis: [
      { method: 'GET', path: '/v1/mch/trades', permission: 'mch.trade.read' },
      { method: 'GET', path: '/v1/mch/trades/detail', permission: 'mch.trade.detail' },
      { method: 'POST', path: '/v1/mch/refunds', permission: 'mch.refund.apply' }
    ],
    gaps: ['交易导出'],
    notes:
      '清单写 trade.order.read/trade.refund.create；商户端实际为 mch.trade.read + mch.refund.apply'
  },
  {
    pageId: 'P-MC-03',
    title: '退款',
    end: 'mch',
    path: '/mch/refunds',
    permission: 'mch.refund.read',
    apis: [
      { method: 'GET', path: '/v1/mch/refunds', permission: 'mch.refund.read' },
      { method: 'GET', path: '/v1/mch/refunds/detail', permission: 'mch.refund.detail' },
      { method: 'POST', path: '/v1/mch/refunds', permission: 'mch.refund.apply' },
      { method: 'POST', path: '/v1/mch/refunds/approve', permission: 'mch.refund.approve' },
      { method: 'POST', path: '/v1/mch/refunds/execute', permission: 'mch.refund.execute' }
    ],
    gaps: [],
    notes: '清单写 trade.refund.read/write；商户端实际为 mch.refund.*'
  },
  {
    pageId: 'P-MC-04',
    title: '结算记录',
    end: 'mch',
    path: '/mch/settlements',
    permission: 'mch.settlement.read',
    apis: [
      { method: 'GET', path: '/v1/mch/settlements', permission: 'mch.settlement.read' },
      { method: 'GET', path: '/v1/mch/settlements/detail', permission: 'mch.settlement.detail' }
    ],
    gaps: ['结算单下载'],
    notes: '清单写 finance.settlement.read；实际为 mch.settlement.read'
  },
  {
    pageId: 'P-MC-05',
    title: '对账',
    end: 'mch',
    path: '/mch/recon',
    permission: 'mch.recon.read',
    apis: [
      { method: 'GET', path: '/v1/mch/recon/batches', permission: 'mch.recon.read' },
      { method: 'GET', path: '/v1/mch/recon/batches/detail', permission: 'mch.recon.detail' },
      { method: 'GET', path: '/v1/mch/recon/batches/download', permission: 'mch.recon.download' }
    ],
    gaps: [],
    notes: '清单写 finance.recon.read；实际为 mch.recon.read'
  },
  {
    pageId: 'P-MC-06',
    title: '发票',
    end: 'mch',
    path: '/mch/invoices',
    permission: 'mch.invoice.read',
    apis: [
      { method: 'GET', path: '/v1/mch/invoices', permission: 'mch.invoice.read' },
      { method: 'POST', path: '/v1/mch/invoices', permission: 'mch.invoice.apply' },
      { method: 'GET', path: '/v1/mch/invoices/detail', permission: 'mch.invoice.detail' }
    ],
    gaps: ['发票下载'],
    notes: '清单写 finance.invoice.write；商户端实际为 mch.invoice.read/apply'
  },
  {
    pageId: 'P-MC-07',
    title: '门店资料',
    end: 'mch',
    path: '/mch/stores',
    permission: 'mch.store.read',
    apis: [
      { method: 'GET', path: '/v1/mch/stores', permission: 'mch.store.read' },
      { method: 'POST', path: '/v1/mch/stores', permission: 'mch.store.write' },
      { method: 'POST', path: '/v1/mch/stores/status', permission: 'mch.store.status' }
    ],
    gaps: [],
    notes: '清单写 merchant.store.write；实际为 mch.store.write/status'
  },
  {
    pageId: 'P-MC-08',
    title: '终端状态',
    end: 'mch',
    path: '/mch/terminals',
    permission: 'mch.terminal.read',
    apis: [
      { method: 'GET', path: '/v1/mch/terminals', permission: 'mch.terminal.read' },
      { method: 'POST', path: '/v1/mch/terminals', permission: 'mch.terminal.write' },
      { method: 'POST', path: '/v1/mch/terminals/unbind', permission: 'mch.terminal.unbind' }
    ],
    gaps: [],
    notes: '清单写 merchant.terminal.write；实际为 mch.terminal.write/unbind'
  },
  {
    pageId: 'P-MC-09',
    title: '应用与对接',
    end: 'mch',
    path: '/mch/apps',
    permission: 'mch.app.read',
    apis: [
      { method: 'GET', path: '/v1/mch/apps', permission: 'mch.app.read' },
      { method: 'POST', path: '/v1/mch/apps', permission: 'mch.app.write' },
      { method: 'POST', path: '/v1/mch/apps/rotate', permission: 'mch.app.rotate' },
      { method: 'POST', path: '/v1/mch/apps/status', permission: 'mch.app.status' }
    ],
    gaps: [],
    notes: '清单写 merchant.app.write；实际拆为 mch.app.write/rotate/status'
  },
  {
    pageId: 'P-MC-10',
    title: '员工账号',
    end: 'mch',
    path: '/mch/staff',
    permission: 'mch.staff.read',
    apis: [
      { method: 'GET', path: '/v1/mch/staff', permission: 'mch.staff.read' },
      { method: 'POST', path: '/v1/mch/staff', permission: 'mch.staff.create' },
      { method: 'POST', path: '/v1/mch/staff/role', permission: 'mch.staff.role' },
      { method: 'POST', path: '/v1/mch/staff/status', permission: 'mch.staff.status' }
    ],
    gaps: [],
    notes: '清单写 merchant.staff.write；实际拆为 mch.staff.create/role/status'
  },
  {
    pageId: 'P-MC-11',
    title: '公告与帮助',
    end: 'mch',
    path: '/mch/help',
    permission: 'mch.ticket.read',
    apis: [
      { method: 'GET', path: '/v1/mch/tickets', permission: 'mch.ticket.read' },
      { method: 'GET', path: '/v1/mch/tickets/detail', permission: 'mch.ticket.detail' },
      { method: 'POST', path: '/v1/mch/tickets', permission: 'mch.ticket.create' },
      { method: 'POST', path: '/v1/mch/tickets/reply', permission: 'mch.ticket.reply' }
    ],
    gaps: [],
    notes: '清单写 ticket.write；商户端实际为 mch.ticket.create/reply'
  },
  {
    pageId: 'P-MC-12',
    title: '商户资料',
    end: 'mch',
    path: '/mch/profile',
    permission: 'mch.profile.read',
    apis: [
      { method: 'GET', path: '/v1/mch/profile', permission: 'mch.profile.read' },
      { method: 'POST', path: '/v1/mch/profile', permission: 'mch.profile.update' },
      { method: 'POST', path: '/v1/mch/apply', permission: 'mch.apply.write' },
      { method: 'POST', path: '/v1/mch/entity/{type}', permission: 'mch.entity.write' }
    ],
    gaps: [],
    notes: '清单写 merchant.profile.write；商户端实际为 mch.profile.update + mch.apply.write'
  },
  {
    pageId: 'P-DM-01',
    title: '直连首页',
    end: 'dm',
    path: '/dm/home',
    permission: 'dm.home.read',
    apis: [{ method: 'GET', path: '/v1/dm/home', permission: 'dm.home.read' }],
    gaps: [],
    notes: '清单写“首页读权限”；冻结为 dm.home.read'
  },
  {
    pageId: 'P-DM-02',
    title: '交易查询',
    end: 'dm',
    path: '/dm/trades',
    permission: 'dm.trade.read',
    apis: [
      { method: 'GET', path: '/v1/dm/trades', permission: 'dm.trade.read' },
      { method: 'GET', path: '/v1/dm/trades/detail', permission: 'dm.trade.detail' },
      { method: 'POST', path: '/v1/dm/refunds', permission: 'dm.refund.apply' }
    ],
    gaps: [],
    notes:
      '清单写 trade.order.read/trade.refund.create；直连端实际为 dm.trade.read + dm.refund.apply'
  },
  {
    pageId: 'P-DM-03',
    title: '结算记录',
    end: 'dm',
    path: '/dm/settlements',
    permission: 'dm.settlement.read',
    apis: [
      { method: 'GET', path: '/v1/dm/settlements', permission: 'dm.settlement.read' },
      { method: 'GET', path: '/v1/dm/settlements/detail', permission: 'dm.settlement.detail' }
    ],
    gaps: ['结算单下载'],
    notes: '清单写 finance.settlement.read；实际为 dm.settlement.read'
  },
  {
    pageId: 'P-DM-04',
    title: '应用与对接',
    end: 'dm',
    path: '/dm/apps',
    permission: 'dm.app.read',
    apis: [
      { method: 'GET', path: '/v1/dm/apps', permission: 'dm.app.read' },
      { method: 'POST', path: '/v1/dm/apps', permission: 'dm.app.create' },
      { method: 'POST', path: '/v1/dm/apps/rotate', permission: 'dm.app.rotate' }
    ],
    gaps: [],
    notes: '清单写 merchant.app.write；直连端实际为 dm.app.create/rotate'
  },
  {
    pageId: 'P-DM-05',
    title: '商户资料',
    end: 'dm',
    path: '/dm/profile',
    permission: 'dm.profile.read',
    apis: [
      { method: 'GET', path: '/v1/dm/profile', permission: 'dm.profile.read' },
      { method: 'POST', path: '/v1/dm/profile', permission: 'dm.profile.update' },
      { method: 'POST', path: '/v1/dm/profile/submit', permission: 'dm.profile.submit' }
    ],
    gaps: [],
    notes: '清单写 merchant.profile.write；直连端实际为 dm.profile.update/submit'
  },

  // ------------------------------------------------------------------
  // 以下 22 页为 v5 补齐（需求 §4.10 / §4.13 / §5.6 / §5.7 / §6.12 /
  // §6.13 / §7.1 / §9.9 / §11.4 / §13 / §14.2 / §15.6 / §3.12.3）。
  // 编号按 `docs/ux/IA-四端信息架构-20261208.md` §6.2 顺延，不跳号。
  // ------------------------------------------------------------------

  {
    pageId: 'P-OP-17',
    title: '渠道新建与编辑',
    end: 'op',
    path: '/admin/channel/edit',
    permission: 'channel.channel.create',
    apis: [
      { method: 'POST', path: '/v1/admin/channel/create', permission: 'channel.channel.create' },
      { method: 'POST', path: '/v1/admin/channel/update', permission: 'channel.channel.create' }
    ],
    gaps: ['渠道编码与类型创建后锁定、下线顺序硬约束在服务端校验'],
    notes: '需求 §4.10.1、AUD-13。新建即 OFFLINE，不进路由候选集'
  },
  {
    pageId: 'P-OP-18',
    title: '号源新建与迁移换绑',
    end: 'op',
    path: '/admin/channel/source-edit',
    permission: 'channel.source.create',
    apis: [
      { method: 'POST', path: '/v1/admin/source/create', permission: 'channel.source.create' },
      { method: 'POST', path: '/v1/admin/source/migrate', permission: 'channel.source.create' }
    ],
    gaps: [],
    notes: '需求 §4.10.2、§4.8。归属服务商/渠道/模式不可改，只能迁移'
  },
  {
    pageId: 'P-OP-19',
    title: '号源分配视图',
    end: 'op',
    path: '/admin/channel/allocation',
    permission: 'channel.source.read',
    apis: [
      { method: 'GET', path: '/v1/admin/source/allocation', permission: 'channel.source.read' },
      {
        method: 'POST',
        path: '/v1/admin/source/reserve',
        permission: 'channel.capacity.reserve'
      }
    ],
    gaps: ['机动比例配置', '回收前在途校验'],
    notes: '需求 §4.10.4。双视角（按号源/按商户）+ 机动池 + 分配审计'
  },
  {
    pageId: 'P-OP-20',
    title: '渠道进件与映射台账',
    end: 'op',
    path: '/admin/channel/mappings',
    permission: 'merchant.applyment.read',
    apis: [
      { method: 'GET', path: '/v1/admin/channel/mappings', permission: 'merchant.applyment.read' }
    ],
    gaps: [],
    notes: '需求 §4.13.5、AUD-03、AUD-10。一商户一号，平台号代替子商户号被拒'
  },
  {
    pageId: 'P-OP-21',
    title: '授权令牌与证书台账',
    end: 'op',
    path: '/admin/channel/credentials',
    permission: 'channel.credential.list',
    apis: [
      { method: 'GET', path: '/v1/admin/source/credential/list', permission: 'channel.credential.list' },
      {
        method: 'GET',
        path: '/v1/admin/source/credential/expiring',
        permission: 'channel.credential.expiring'
      },
      { method: 'POST', path: '/v1/admin/source/credential', permission: 'channel.credential.write' },
      {
        method: 'POST',
        path: '/v1/admin/source/credential/activate',
        permission: 'channel.credential.activate'
      }
    ],
    gaps: [],
    notes: '需求 §4.12、AUD-02/06。只显末 4 位 + 到期日；30/15/7 天预警'
  },
  {
    pageId: 'P-OP-22',
    title: '接口配置与联调清单',
    end: 'op',
    path: '/admin/channel/integration',
    permission: 'channel.param.read',
    apis: [
      { method: 'GET', path: '/v1/admin/source/param', permission: 'channel.param.read' },
      { method: 'POST', path: '/v1/admin/source/param', permission: 'channel.param.write' }
    ],
    gaps: ['联调清单验收记录表'],
    notes: '需求 §4.13.7、AUD-11。未过联调清单的号源无法上线；配置只读+变更走审批'
  },
  {
    pageId: 'P-OP-23',
    title: '费率与分润配置中心',
    end: 'op',
    path: '/admin/finance/rates',
    permission: 'rate.version.read',
    apis: [
      { method: 'GET', path: '/v1/admin/rate/list', permission: 'rate.version.read' },
      { method: 'GET', path: '/v1/admin/rate/detail', permission: 'rate.version.detail' },
      { method: 'POST', path: '/v1/admin/rate/trial', permission: 'rate.version.trial' },
      { method: 'POST', path: '/v1/admin/rate/save', permission: 'rate.version.save' },
      { method: 'POST', path: '/v1/admin/rate/approve', permission: 'rate.version.approval' },
      { method: 'POST', path: '/v1/admin/rate/effect', permission: 'rate.version.effect' },
      { method: 'POST', path: '/v1/admin/rate/rollback', permission: 'rate.version.rollback' },
      { method: 'POST', path: '/v1/admin/rate/batch', permission: 'rate.version.batch' }
    ],
    gaps: [],
    notes:
      '需求 §5.7、AUD-14。恒等式 商户费率=成本+分润+留存；三级代理逐级递减（相等允许、倒挂拒绝）；调价五步'
  },
  {
    pageId: 'P-OP-24',
    title: '统一导出中心',
    end: 'op',
    path: '/admin/govern/exports',
    permission: 'export.task.read',
    apis: [
      { method: 'GET', path: '/v1/admin/export/tasks', permission: 'export.task.read' },
      { method: 'POST', path: '/v1/admin/export/{type}', permission: 'export.task.create' },
      { method: 'GET', path: '/v1/admin/export/{export_no}', permission: 'export.task.read' },
      { method: 'GET', path: '/v1/admin/export/{export_no}/download', permission: 'export.task.download' }
    ],
    gaps: ['5000 行同步/异步切换阈值'],
    notes: '需求 §3.12.3。7 天有效、文件哈希、下载次数、水印、5 分钟幂等'
  },
  {
    pageId: 'P-OP-25',
    title: '商户资质台账',
    end: 'op',
    path: '/admin/mch/qualifications',
    permission: 'merchant.kyc.read',
    apis: [
      { method: 'GET', path: '/v1/admin/kyc/list', permission: 'merchant.kyc.read' },
      { method: 'POST', path: '/v1/admin/kyc/submit', permission: 'merchant.kyc.submit' },
      { method: 'POST', path: '/v1/admin/kyc/approve', permission: 'merchant.kyc.approve' },
      { method: 'POST', path: '/v1/admin/kyc/reject', permission: 'merchant.kyc.reject' }
    ],
    gaps: [],
    notes: '需求 §6.12。类型/证号/有效期/发证机关/年检/版本；类目↔必备资质联动；到期限制新增'
  },
  {
    pageId: 'P-OP-26',
    title: '停用作业链',
    end: 'op',
    path: '/admin/mch/deactivate',
    permission: 'merchant.deactivate.list',
    apis: [
      { method: 'GET', path: '/v1/admin/deactivate/orders', permission: 'merchant.deactivate.list' },
      {
        method: 'GET',
        path: '/v1/admin/deactivate/orders/detail',
        permission: 'merchant.deactivate.detail'
      },
      {
        method: 'GET',
        path: '/v1/admin/deactivate/orders/items',
        permission: 'merchant.deactivate.items'
      },
      {
        method: 'POST',
        path: '/v1/admin/deactivate/orders/advance',
        permission: 'merchant.deactivate.advance'
      },
      {
        method: 'POST',
        path: '/v1/admin/deactivate/orders/approve',
        permission: 'merchant.deactivate.approve'
      }
    ],
    gaps: [],
    notes: '需求 §5.5、§6.13.2、AUD-18。六步链；影响面预览 + 在途逐笔确认；审批通过才改状态'
  },
  {
    pageId: 'P-OP-27',
    title: '日志中心',
    end: 'op',
    path: '/admin/govern/logs',
    permission: 'gov.audit.log.search',
    apis: [
      { method: 'GET', path: '/v1/admin/logs', permission: 'gov.audit.log.search' },
      { method: 'GET', path: '/v1/admin/logs/detail', permission: 'gov.audit.log.detail' },
      { method: 'GET', path: '/v1/admin/logs/trace', permission: 'gov.audit.log.trace' },
      { method: 'GET', path: '/v1/admin/logs/chain-verify', permission: 'gov.audit.log.chainverify' },
      { method: 'GET', path: '/v1/admin/logs/categories', permission: 'gov.audit.log.categories' }
    ],
    gaps: [],
    notes: '需求 §15.6、AUD-16。8 类日志；哈希链 WORM；跨租户查询被拒'
  },
  {
    pageId: 'P-OP-28',
    title: '任务定义管理',
    end: 'op',
    path: '/admin/govern/job-definitions',
    permission: 'job.definition.read',
    apis: [
      { method: 'GET', path: '/v1/admin/job/definitions', permission: 'job.definition.read' },
      { method: 'GET', path: '/v1/admin/job/definition', permission: 'job.definition.get' },
      { method: 'POST', path: '/v1/admin/job/definition/create', permission: 'job.definition.create' },
      { method: 'POST', path: '/v1/admin/job/definition/edit', permission: 'job.definition.edit' },
      {
        method: 'POST',
        path: '/v1/admin/job/definition/disable',
        permission: 'job.definition.disable'
      },
      { method: 'POST', path: '/v1/admin/job/definition/enable', permission: 'job.definition.enable' },
      { method: 'POST', path: '/v1/admin/job/definition/copy', permission: 'job.definition.copy' }
    ],
    gaps: [],
    notes: '需求 §15.4.1–15.4.4、AUD-15。6 位 cron；分片不可改；资金类唯一职责禁停用；归档类禁重跑'
  },
  {
    pageId: 'P-SP-11',
    title: '商户停用申请',
    end: 'sp',
    path: '/partner/merchant-deactivate',
    permission: 'sp.merchant.deactivate',
    apis: [
      {
        method: 'POST',
        path: '/v1/partner/merchants/status',
        permission: 'sp.merchant.deactivate'
      }
    ],
    gaps: [
      '影响面预览与在途逐笔确认接口',
      '后端快照权限码口径为 sp.merchant.status（本页 permission 仍用 sp.merchant.deactivate，视图与 app-config 同码，本轮不扩大范围）'
    ],
    notes: '需求 §6.13.2、AUD-18。只生成申请单，平台审批前状态不变'
  },
  {
    pageId: 'P-SP-12',
    title: '商户资质台账与到期预警',
    end: 'sp',
    path: '/partner/qualifications',
    permission: 'sp.qualification.read',
    apis: [],
    gaps: ['GET /v1/partner/qualifications（商户资质台账与到期预警）后端不存在'],
    notes: '需求 §6.12。只见本服务商名下商户资质'
  },
  {
    pageId: 'P-SP-13',
    title: '号源分配视图（自家）',
    end: 'sp',
    path: '/partner/source-allocation',
    permission: 'sp.source.alloc',
    apis: [],
    gaps: [
      '分配与回收写接口',
      'GET /v1/partner/source-allocation（服务商号源分配视图）后端不存在'
    ],
    notes: '需求 §4.10.4。只给本服务商名下商户，无成本字段'
  },
  {
    pageId: 'P-SP-14',
    title: '分润规则与商户费率',
    end: 'sp',
    path: '/partner/rate',
    permission: 'sp.rate.read',
    apis: [
      {
        method: 'POST',
        path: '/v1/partner/rate/self-adjust',
        permission: 'rate.version.selfadjust'
      }
    ],
    gaps: ['GET/POST /v1/partner/rate（费率列表与配置）后端不存在，费率列表未接入'],
    notes: '需求 §5.7.5。只给"最低可设费率"结果值，不显示成本构成；越界拒绝不截断'
  },
  {
    pageId: 'P-SP-15',
    title: '子账号与角色',
    end: 'sp',
    path: '/partner/staff',
    permission: 'sp.staff.read',
    apis: [],
    gaps: [
      '子账号写接口（建/改角色/停用/重置/交接）',
      'GET /v1/partner/staff、GET /v1/partner/roles（子账号与角色）后端不存在'
    ],
    notes: '需求 §5.6.3。自建角色不得含平台专属码；数据域只能是 SERVICE_PROVIDER 子集'
  },
  {
    pageId: 'P-SP-16',
    title: '渠道授权状态',
    end: 'sp',
    path: '/partner/channel-auth',
    permission: 'sp.channelauth.read',
    apis: [],
    gaps: ['重授权发起接口', 'GET /v1/partner/channel-auth（渠道授权状态）后端不存在'],
    notes: '需求 §18.1、AUD-02。临期标"待重授权"并给发起入口'
  },
  {
    pageId: 'P-MC-13',
    title: '收款码',
    end: 'mch',
    path: '/mch/qrcodes',
    permission: 'mch.qr.read',
    apis: [{ method: 'GET', path: '/v1/mch/qrcodes', permission: 'mch.qr.read' }],
    gaps: ['收款码生成/下载接口', '收款测试（接入自检）'],
    notes: '需求 §18.1、§4。门店固定码 / 终端码；收款测试必须 P0'
  },
  {
    pageId: 'P-MC-14',
    title: '自有资质台账',
    end: 'mch',
    path: '/mch/qualifications',
    permission: 'mch.qualification.read',
    apis: [
      { method: 'GET', path: '/v1/mch/qualifications', permission: 'mch.qualification.read' }
    ],
    gaps: ['资质提交接口'],
    notes: '需求 §6.12。到期提醒；类目必备资质联动'
  },
  {
    pageId: 'P-MC-15',
    title: '风险处置查看',
    end: 'mch',
    path: '/mch/risk',
    permission: 'mch.risk.read',
    apis: [
      { method: 'GET', path: '/v1/mch/risk/dispositions', permission: 'mch.risk.read' }
    ],
    gaps: ['申诉接口'],
    notes: '需求 §12.3。四项联动（限制新增 / 单笔限额减半 / 解除限制）；给理由与期限'
  },
  {
    pageId: 'P-MC-16',
    title: '接入自检',
    end: 'mch',
    path: '/mch/selfcheck',
    permission: 'mch.app.read',
    apis: [{ method: 'POST', path: '/v1/mch/selfcheck', permission: 'mch.app.read' }],
    gaps: [],
    notes: '需求 08 §4.1。GET/POST ping、签名自测、回调测试、沙箱首笔；失败带 request_id',
    // 注册保留供审计，但四端 app-config 无对应组件、mch 菜单也无入口。
    // 后端 /v1/mch/selfcheck 零命中 → 按 §18.2 L3515 归档，不生成路由（避免占位页可点击）。
    archived: true
  },
  {
    pageId: 'P-DM-06',
    title: '渠道签约关系',
    end: 'dm',
    path: '/dm/channel-sign',
    permission: 'dm.profile.read',
    apis: [{ method: 'GET', path: '/v1/dm/profile', permission: 'dm.profile.read' }],
    gaps: ['签约关系独立接口与协议版本台账'],
    notes: '需求 §7、§18.1。自有商户号 / 协议版本；不经服务商与号源'
  },
  {
    pageId: 'P-DM-07',
    title: '门店与独立结算',
    end: 'dm',
    path: '/dm/settle-config',
    permission: 'dm.settlement.read',
    apis: [
      { method: 'GET', path: '/v1/dm/settlements', permission: 'dm.settlement.read' }
    ],
    gaps: ['独立结算配置写接口'],
    notes: '需求 §7。独立结算走渠道直连；合单前置之一'
  },
  {
    pageId: 'P-DM-08',
    title: '合单能力',
    end: 'dm',
    path: '/dm/combine',
    permission: 'dm.profile.update',
    apis: [{ method: 'POST', path: '/v1/dm/profile', permission: 'dm.profile.update' }],
    gaps: ['合单下单/查询/退款'],
    notes: '需求 §7。四前置：协议、渠道、风控、独立结算；预授权为预留'
  },
  {
    pageId: 'P-DM-09',
    title: '对账与差异',
    end: 'dm',
    path: '/dm/recon',
    permission: 'dm.settlement.read',
    apis: [
      { method: 'GET', path: '/v1/dm/settlements', permission: 'dm.settlement.read' }
    ],
    gaps: ['直连对账批次与差异接口'],
    notes: '需求 §18.1。直连独立对账，与服务商不可见'
  },

  // 财务中心拆分（裁决：docs/ux/财务页签拆分落地单-20261208.md）
  // 原 P-OP-07 一个容器挂 7 个页签、各自依赖不同权限码，导致只持单一财务权限的
  // 岗位进不了菜单（容器门票取了最窄的 finance.settlement.read）。按独立权限码拆分。
  {
    pageId: 'P-OP-29',
    title: '划付与账户',
    end: 'op',
    path: '/admin/finance/payouts',
    permission: 'finance.payout.read',
    apis: [
      { method: 'GET', path: '/v1/admin/settle/payouts', permission: 'finance.payout.read' },
      { method: 'POST', path: '/v1/admin/settle/payouts/create', permission: 'finance.payout.create' },
      { method: 'POST', path: '/v1/admin/settle/payouts/review', permission: 'finance.payout.review' },
      { method: 'GET', path: '/v1/admin/settle/balances', permission: 'finance.settlement.balanceread' },
      { method: 'GET', path: '/v1/admin/settle/account/flow', permission: 'finance.settlement.flowread' }
    ],
    gaps: ['划付回单对账'],
    notes: '需求 §10.3、§10.4。划付双人复核不设金额阈值；账户同页因为余额变化主因是划付'
  },
  {
    pageId: 'P-OP-30',
    title: '对账与差异',
    end: 'op',
    path: '/admin/finance/recon',
    permission: 'finance.recon.read',
    apis: [
      { method: 'GET', path: '/v1/admin/recon/batches', permission: 'finance.recon.read' },
      { method: 'GET', path: '/v1/admin/recon/diffs', permission: 'finance.recon.diffread' },
      { method: 'POST', path: '/v1/admin/recon/diffs/handle', permission: 'finance.recon.write' }
    ],
    gaps: ['第二轮对账入口', '差异八类完整枚举'],
    notes: '需求 §11。差异八类 + 处置五动作 + 24 小时终态；五动作全部双人复核'
  },
  {
    pageId: 'P-OP-31',
    title: '发票',
    end: 'op',
    path: '/admin/finance/invoices',
    permission: 'finance.invoice.read',
    apis: [
      { method: 'GET', path: '/v1/admin/settle/invoices', permission: 'finance.invoice.read' },
      { method: 'POST', path: '/v1/admin/settle/invoice', permission: 'finance.invoice.write' }
    ],
    gaps: ['发票下载'],
    notes: '需求 §11.5。价税分离；罚没与违约金单独科目、单独开票、不与其他科目互抵'
  },
  {
    pageId: 'P-OP-32',
    title: '调账与冲正',
    end: 'op',
    path: '/admin/finance/adjustments',
    permission: 'finance.adjust.create',
    apis: [
      { method: 'POST', path: '/v1/admin/settle/ledger/post', permission: 'finance.adjust.create' },
      { method: 'POST', path: '/v1/admin/settle/ledger/reverse', permission: 'finance.adjust.create' }
    ],
    gaps: ['调账凭证查询'],
    notes: '需求 §11.4、§17T。冲正是等额反向凭证、原单不删；双人复核'
  },
  {
    pageId: 'P-OP-33',
    title: '分账',
    end: 'op',
    path: '/admin/finance/splits',
    permission: 'finance.split.create',
    apis: [
      { method: 'POST', path: '/v1/admin/settle/split', permission: 'finance.split.create' }
    ],
    gaps: ['分账接收方建档与准入', '分账回退'],
    notes:
      '需求 §10.2。上限取 min(渠道上限, 商户授权额度, 平台风控限额)，任一为空按 0 计、不得用渠道上限兜底；退款先分账回退再退本金'
  },
  {
    pageId: 'P-OP-34',
    title: '保证金',
    end: 'op',
    path: '/admin/finance/deposits',
    permission: 'finance.deposit.read',
    apis: [
      { method: 'GET', path: '/v1/admin/mch/guarantee', permission: 'finance.deposit.read' },
      { method: 'POST', path: '/v1/admin/mch/guarantee/pay', permission: 'finance.deposit.write' },
      { method: 'POST', path: '/v1/admin/mch/guarantee/refund', permission: 'finance.deposit.review' }
    ],
    gaps: [],
    notes:
      '需求 §10.4、§5.2。负债科目、可退、不计收入；缴纳/冻结/抵扣/退还四动作各生成流水；退还双人复核'
  },

  // ---------------------- 收银台 5 页（不是第五端） ----------------------
  // `end` 必须属于已有四值之一：PageEnd 只有 op|sp|mch|dm，加第 5 个值会破坏
  // F10 §1.1「10 = 4端 + 4包 + 2工具」的分母。收银台归入 op 端**构建归属**，
  // 业务语义由 notes 表达：无会话、无菜单、无历史，只持有本次交易上下文。
  {
    pageId: 'P-CS-01',
    title: '收银台收款',
    end: 'op',
    path: '/cashier/pay',
    permission: 'cashier.pay',
    apis: [
      { method: 'POST', path: '/v1/pay/unified', permission: 'cashier.pay' },
      { method: 'POST', path: '/v1/pay/query', permission: 'cashier.query' }
    ],
    gaps: ['一次性令牌与收银员 12 小时会话'],
    notes:
      '需求 §18.1 / 08 §6。收银台不是第五端：无账号体系、无菜单、不查历史；金额由服务端下发，不接受前端传入',
    archived: true
  },
  {
    pageId: 'P-CS-02',
    title: '收银台查单',
    end: 'op',
    path: '/cashier/query',
    permission: 'cashier.query',
    apis: [{ method: 'POST', path: '/v1/pay/query', permission: 'cashier.query' }],
    gaps: [],
    notes: '收银台 §18.1。结果以回调或查单为准；刷新页面不得产生新交易',
    archived: true
  },
  {
    pageId: 'P-CS-03',
    title: '收银台退款',
    end: 'op',
    path: '/cashier/refund',
    permission: 'cashier.refund',
    apis: [
      { method: 'POST', path: '/v1/refund/apply', permission: 'cashier.refund' },
      { method: 'POST', path: '/v1/refund/query', permission: 'cashier.query' }
    ],
    gaps: [],
    notes: '收银台 §18.1。按角色开关：店长可退，收银员默认只能查',
    archived: true
  },
  {
    pageId: 'P-CS-04',
    title: '收银台交班结算',
    end: 'op',
    path: '/cashier/shift',
    permission: 'cashier.shift',
    apis: [{ method: 'POST', path: '/v1/pay/query', permission: 'cashier.query' }],
    gaps: ['交班汇总与签退接口'],
    notes: '收银台 §18.1。收银员持 12 小时会话，单机单操作员；只汇总本班次，不展示跨日历史',
    archived: true
  },
  {
    pageId: 'P-CS-05',
    title: '收银台错误页',
    end: 'op',
    path: '/cashier/error',
    permission: 'cashier.pay',
    apis: [],
    gaps: [],
    notes: '收银台 §18.1。错误码 + request_id + 下一步动作；不加载第三方脚本',
    archived: true
  }
] as const satisfies readonly PageRegistryEntry[]

export type PageId = (typeof PAGE_REGISTRY)[number]['pageId']

export const PAGE_REGISTRY_BY_ID: ReadonlyMap<string, PageRegistryEntry> = new Map(
  PAGE_REGISTRY.map((entry) => [entry.pageId, entry])
)

/** 归档判定。集中一处，避免 as const 元组上直接读可选字段的类型收窄问题。 */
export function isArchivedPage(entry: PageRegistryEntry): boolean {
  return entry.archived === true
}

/**
 * 某端的**可路由**页面。归档页（收银台 5 页、P-MC-16）注册数据仍在 `PAGE_REGISTRY`，
 * 但不进入路由/菜单消费链，避免"可点击但不可用"。有审计需要全量时直接读 `PAGE_REGISTRY`。
 */
export function pagesForEnd(end: PageEnd): readonly PageRegistryEntry[] {
  return PAGE_REGISTRY.filter((entry) => entry.end === end && !isArchivedPage(entry))
}

/**
 * 四端路由注册：页面组件由端注入，默认使用懒加载占位。
 * 页面内容与 API 取数在 P3-06 起逐页实现。
 */
export function createPageRoutes(
  end: PageEnd,
  loadPlaceholder: () => Promise<Component>,
  overrides: Partial<Record<string, () => Promise<Component>>> = {}
): readonly ConsoleRouteConfig[] {
  return pagesForEnd(end).map((entry) => {
    const load = overrides[entry.pageId] ?? loadPlaceholder
    return {
      path: entry.path,
      name: entry.pageId,
      component: defineAsyncComponent(load),
      props: { pageId: entry.pageId, title: entry.title },
      meta: {
        pageId: entry.pageId,
        title: entry.title,
        permission: entry.permission,
        requiresAuth: true
      }
    }
  })
}
