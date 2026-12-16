import { entry, type Dict } from './types'

/**
 * 组织与权限相关枚举（角色码、组织类型）。
 *
 * 角色码在页面上的问题最刺眼：`R_PLATFORM_ADMIN` 直接出现在"角色与权限"列表里，
 * 运营看到的是内部实现细节而不是"平台管理员"。
 */

/**
 * 角色码。
 *
 * `remark` 写清"这个角色能干什么"，因为角色列表页最常被问的问题就是
 * "R_SP_OPS_CUSTOM 和 R_SP_ADMIN 有什么不同"——以前只能去翻文档。
 */
export const ROLE_CODE: Dict = [
  entry('R_PLATFORM_ADMIN', '平台管理员', 'default', '平台侧最高权限，可配置全局参数与代操作'),
  entry('R_PLATFORM_OPS', '平台运营', 'default', '日常运营：渠道、商户、路由、对账处置'),
  entry('R_PLATFORM_FINANCE', '平台财务', 'default', '结算、划付复核、对账差异处置'),
  entry('R_PLATFORM_RISK', '平台风控', 'default', '规则、名单、巡检、处置与报送'),
  entry('R_PLATFORM_AUDIT', '平台审计', 'default', '只读 + 审计日志导出，不能改业务数据'),
  entry('R_SP_ADMIN', '服务商管理员', 'default', '服务商侧最高权限，管理本服务商及其下级'),
  entry('R_SP_OPS', '服务商运营', 'default', '办理本服务商名下商户与进件'),
  entry('R_SP_OPS_CUSTOM', '服务商自定义运营', 'default', '按白名单裁剪的服务商运营角色'),
  entry('R_SP_FINANCE', '服务商财务', 'default', '查看分润、对账与结算单'),
  entry('R_MCH_ADMIN', '商户管理员', 'default', '商户侧最高权限，管理门店与密钥'),
  entry('R_MCH_VIEWER', '商户查看者', 'default', '只读交易与账单'),
  entry('MCH_ADMIN', '商户管理员', 'default', '同 R_MCH_ADMIN，接口短码'),
  entry('MCH_VIEWER', '商户查看者', 'default', '同 R_MCH_VIEWER，接口短码')
]

/** 组织层级类型（账号归属）。 */
export const ORG_TYPE: Dict = [
  entry('PLATFORM', '平台', 'default'),
  entry('SERVICE_PROVIDER', '服务商', 'default'),
  entry('MERCHANT', '商户', 'default'),
  entry('MCH', '商户', 'default', '同 MERCHANT，接口短码'),
  entry('TENANT', '租户', 'default'),
  entry('DIRECT_MERCHANT', '直连商户', 'default', '归属服务商固定为 0，对服务商不可见')
]

/** 审批单类型。 */
export const APPROVAL_TYPE: Dict = [
  entry('CHANNEL_CREATE', '新建渠道', 'default'),
  entry('CHANNEL_CAPABILITY', '变更能力矩阵', 'default'),
  entry('CHANNEL_INTERFACE', '变更接口配置', 'default'),
  entry('CHANNEL_COST', '变更默认成本版本', 'default'),
  entry('ROUTE_RULE', '路由规则变更', 'default'),
  entry('FEE_CHANGE', '费率变更', 'default'),
  entry('PAYOUT', '划付复核', 'default'),
  entry('ACT_AS', '代操作申请', 'default'),
  entry('CONFIG_PUBLISH', '平台配置发布', 'default')
]

/** 审批状态。 */
export const APPROVAL_STATUS: Dict = [
  entry('PENDING', '待审批', 'processing'),
  entry('APPROVED', '审批通过', 'success'),
  entry('REJECTED', '已驳回', 'error'),
  entry('EXECUTED', '已执行落库', 'success', '审批通过 ≠ 已生效，需执行落库'),
  entry('WITHDRAWN', '已撤回', 'default')
]

/** 二次确认 / 危险动作的确认方式。 */
export const CONFIRM_LEVEL: Dict = [
  entry('SINGLE', '单人确认', 'default'),
  entry('DOUBLE', '双人复核', 'warning', '划付等资金类动作必须双人'),
  entry('APPROVAL', '走审批单', 'processing')
]

/**
 * 主体类型（停用/注销申请的对象）。
 *
 * `SP` / `MCH` 是接口短码；运营在列表里看到的是"服务商/商户"，
 * 这决定了停用作业链要跑哪一套前置检查（服务商要查名下商户，商户要查门店与号源）。
 */
export const SUBJECT_TYPE: Dict = [
  entry('SP', '服务商', 'default', '需先确认名下商户已迁移或已停用'),
  entry('MCH', '商户', 'default', '需先确认门店、号源、密钥已处理'),
  entry('DM', '直连商户', 'default', '归属服务商固定为 0，独立作业链'),
  entry('PLATFORM', '平台', 'default')
]
