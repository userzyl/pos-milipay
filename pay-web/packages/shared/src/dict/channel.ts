import { entry, type Dict } from './types'

/**
 * 渠道与接入相关枚举。
 *
 * 这些都是"选一次、长期不变"的配置项，用户在表单里必须看到中文；
 * 一旦存进库里就是英文码。字典负责两个方向的翻译。
 */

/**
 * 渠道类型。
 * 必须与需求 §4.7 的四个渠道一致，顺序也按"主流程度"排 ——
 * 新建渠道时微信/支付宝占九成，排在前面减少滚动。
 */
export const CHANNEL_TYPE: Dict = [
  entry('WECHAT', '微信支付', 'default', '微信支付（含服务商模式与直连模式）'),
  entry('ALIPAY', '支付宝', 'default', '支付宝（含 ISV 服务商模式）'),
  entry('UNIONPAY', '银联·银行', 'default', '银联与银行直连通道'),
  entry('DCEP', '数字人民币', 'default', '数币被扫 / 主扫'),
  entry('OTHER', '其他', 'default', '未归入以上四类的通道，需人工确认适配器')
]

/**
 * 接入模式：直签 vs 上游转接。
 * 两者的差别在"谁是签约主体"——直接影响结算与对账口径，所以备注写清。
 */
export const ACCESS_MODE: Dict = [
  entry('DIRECT', '直签', 'default', '平台/服务商直接与渠道签约，成本与结算对平台'),
  entry('TRANSIT', '上游转接', 'default', '经上游通道商转接，成本由上游结算，平台只做分发')
]

/**
 * 结算方式。
 * 只收录文档明确支持的三类；`OTHER` 兜底而非自由输入 ——
 * 自由输入会让对账口径无法收敛（需求 §11 要求差异可解释）。
 */
export const SETTLE_MODE: Dict = [
  entry('T+1', 'T+1（次日结算）', 'default'),
  entry('D+0', 'D+0（当日结算）', 'default'),
  entry('T+0', 'T+0（实时结算）', 'default', '仅部分通道支持，需通道侧开通')
]

/** 渠道状态：与 `status.ts` 的 channel 字典同源语义，这里覆盖"渠道自身"的开关。 */
export const CHANNEL_STATUS: Dict = [
  /*
   * 接口实际返回 ENABLED/DISABLED，而状态机口径是 ONLINE/OFFLINE/MAINTAIN。
   * 两套并存是历史包袱（列表接口先做，状态机后统一），
   * 这里把 ENABLED/DISABLED 登记成别名，避免页面掉回英文码。
   */
  entry('ENABLED', '在线', 'success', '同 ONLINE（接口用码）'),
  entry('DISABLED', '已下线', 'default', '同 OFFLINE（接口用码）'),
  entry('ONLINE', '在线', 'success', '可对外收款，且至少有一个在线号源'),
  entry('MAINTAIN', '维护中', 'warning', '维护窗口内新单返回明确错误码，不进重试风暴'),
  entry('OFFLINE', '已下线', 'default', '不参与路由；新建渠道默认此态'),
  entry('PLANNED', '计划上线', 'processing', '已建档但未走完上线四要素与场景回执')
]

/**
 * 号源状态。
 *
 * 号源有两套并存的码：
 *   - `ACTIVE / WARNING / SUSPENDED / OFFLINE`：号源自身的开关与健康
 *   - `EFFECTIVE / NOT_EFFECTIVE`：权重是否已生效（招投标/调权场景）
 * 两套都登记在同一字典里，因为页面上的"状态"列会混着出现，
 * 分成两个字典会让调用方必须先判断"这是哪个状态"才能取值。
 */
export const SOURCE_STATUS: Dict = [
  entry('ACTIVE', '可用', 'success', '在路由候选集内，可承接交易'),
  entry('WARNING', '预警', 'warning', '额度或成功率触达阈值，仍可用'),
  entry('SUSPENDED', '已暂停', 'default', '人工暂停，不在候选集'),
  entry('OFFLINE', '已离线', 'error', '通道侧不可用，需人工恢复'),
  entry('EFFECTIVE', '已生效', 'success', '权重已生效，参与路由计算'),
  entry('NOT_EFFECTIVE', '未生效', 'default', '权重尚未生效（未到生效时间或被替换）')
]

/** 行业类目（微信/支付宝的经营类目）。 */
export const MERCHANT_CATEGORY: Dict = [
  entry('RESTAURANT', '餐饮', 'default'),
  entry('RETAIL', '零售', 'default'),
  entry('LIVING', '本地生活服务', 'default'),
  entry('PROPERTY', '物业缴费', 'default'),
  entry('EDUCATION', '教育培训', 'default'),
  entry('MEDICAL', '医疗健康', 'default'),
  entry('TRANSPORT', '交通出行', 'default'),
  entry('ENTERTAINMENT', '休闲娱乐', 'default')
]

/** 渠道状态码映射的"结果分类"（渠道返回码 → 平台统一语义）。 */
export const STATUS_MAP_RESULT: Dict = [
  entry('SUCCESS', '成功', 'success', '渠道明确成功'),
  entry('FAILED', '失败', 'error', '渠道明确失败，可释放额度'),
  entry('UNKNOWN', '未知', 'warning', '渠道未给终态，需查单收敛，不得判失败')
]

/** 路由决策结果（五步筛选的落点）。 */
export const ROUTE_DECISION: Dict = [
  entry('SELECTED', '已选中号源', 'success'),
  entry('NO_CANDIDATE', '无候选号源', 'error', '全部被淘汰，需看淘汰原因'),
  entry('CAPABILITY_REJECT', '能力不支持', 'warning', '渠道能力矩阵未开通该场景'),
  entry('QUOTA_EXHAUSTED', '额度耗尽', 'warning'),
  entry('UNBOUND', '未绑定', 'warning', '商户未与该号源建立关联')
]

/**
 * 通用启用/停用状态。
 *
 * 这是全站出现最频繁的一对码（行业类目、路由规则、风控规则、开放应用都用它），
 * 所以单独立一个字典而不是散落成 `status` 的各种变体。
 * 语义：`ENABLED` 表示"规则本身生效"，与"业务是否成功"无关 ——
 * 所以色调用 success/default 而不是 processing/error。
 */
export const ENABLE_STATUS: Dict = [
  entry('ENABLED', '启用', 'success', '规则生效中'),
  entry('ACTIVE', '启用', 'success', '生效中（与 ENABLED 同义，历史数据两种码并存）'),
  entry('DISABLED', '停用', 'default', '规则已停用，不参与匹配'),
  entry('INACTIVE', '停用', 'default', '停用中（与 DISABLED 同义）'),
  entry('DRAFT', '草稿', 'processing', '尚未启用'),
  entry('ARCHIVED', '已归档', 'default', '历史版本，仅供参考')
]

/**
 * 进件七步的步骤码（需求 §6 七步进件）。
 *
 * 首页告警卡里"李四奶茶店（停在 SCENE_CHECK）"就是这里漏了映射：
 * 运营看到的是内部步骤码，而不是"卡在场景回执"这一步。
 */
export const APPLY_STEP: Dict = [
  entry('DRAFT', '草稿', 'default'),
  entry('SUBMIT', '已提交进件', 'processing'),
  entry('REVIEW', '平台审核中', 'processing'),
  entry('SIGN', '待签约', 'warning'),
  entry('REPORT', '报备渠道中', 'processing'),
  entry('SCENE_CHECK', '等场景回执', 'warning', '渠道场景开通回执未到，不得判开通'),
  entry('ACTIVATE', '已激活', 'success')
]


/**
 * 支付单状态（平台统一状态）。
 * 上游渠道原始码（SUCCESS / TRADE_SUCCESS / 0000 等）先经状态映射表收敛到这一组。
 */
export const PAY_STATUS: Dict = [
  entry('SUCCESS', '支付成功', 'success'),
  entry('PAYING', '支付中', 'processing'),
  entry('PROCESSING', '处理中', 'processing'),
  entry('UNKNOWN', '结果未知', 'warning', '渠道未返回明确结果，须查单收敛'),
  entry('FAILED', '支付失败', 'error'),
  entry('CLOSED', '已关闭', 'default'),
  entry('REFUNDED', '已退款', 'default')
]

/** 商户变更类型（主体 / 结算账户 / 费率 / 门店）。 */
export const CHANGE_TYPE: Dict = [
  entry('SUBJECT', '主体信息变更', 'default'),
  entry('SETTLE_ACCOUNT', '结算账户变更', 'default'),
  entry('RATE', '费率变更', 'default'),
  entry('STORE', '门店变更', 'default')
]
