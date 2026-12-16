import { entry, type Dict } from './types'

/**
 * 资金与对账相关枚举。
 *
 * 差异类型与差异池状态是"对账与差异"页最需要中文的地方：
 * `AMOUNT_MISMATCH` / `CHANNEL_ONLY` 这类码，财务看了一头雾水，
 * 而它们恰恰决定"这笔差异该找谁去核"。
 */

/**
 * 对账差异类型。
 * `remark` 直接写"该找谁核"，这是财务处置时唯一想知道的事。
 */
export const RECON_DIFF_TYPE: Dict = [
  entry('AMOUNT_MISMATCH', '金额不一致', 'error', '平台与渠道金额不等，核手续费与优惠分摊'),
  entry('FEE_MISMATCH', '手续费不一致', 'warning', '费率版本不一致或通道侧调价，核成本版本'),
  entry('CHANNEL_ONLY', '渠道单边', 'warning', '渠道有、平台无，多为回调丢失，先查单再补单'),
  entry('PLATFORM_ONLY', '平台单边', 'warning', '平台有、渠道无，多为渠道侧未落账，需渠道侧确认'),
  entry('STATUS_MISMATCH', '状态不一致', 'error', '一方成功一方失败，按渠道终态为准重推'),
  entry('MISSING', '缺失记录', 'error', '整笔缺失，需按流水号逐笔追')
]

/** 差异处置状态。 */
export const RECON_DIFF_STATUS: Dict = [
  entry('PENDING', '待处置', 'warning'),
  entry('PROCESSING', '处置中', 'processing'),
  entry('RESOLVED', '已处置', 'success'),
  entry('IGNORED', '已忽略', 'default', '经复核确认无需处理，需留原因'),
  entry('ESCALATED', '已升级', 'error', '超时未处置，升级到主管')
]

/** 差异处置动作（五动作，需求 §11）。 */
export const RECON_ACTION: Dict = [
  entry('ACCEPT', '认可差异', 'default', '确认差异成立，调整平台账'),
  entry('REJECT', '驳回差异', 'default', '认为渠道侧有误，发起渠道申诉'),
  entry('ADJUST', '调账冲正', 'warning', '生成调账单，走审批'),
  entry('RETRY', '重新推送', 'processing', '向渠道重推交易，适用于渠道单边'),
  entry('ESCALATE', '升级处理', 'error', '转人工/主管，附原因')
]

/** 划付状态。 */
export const PAYOUT_STATUS: Dict = [
  entry('DRAFT', '草稿', 'default'),
  entry('REVIEWED', '已复核', 'processing'),
  entry('SUBMITTED', '已提交银行', 'processing'),
  entry('PAID', '已打款', 'success'),
  entry('FAILED', '打款失败', 'error', '银行退票或账户异常，需核对账户信息'),
  entry('REJECTED', '已拒绝', 'error')
]

/** 结算单状态。 */
export const SETTLEMENT_STATUS: Dict = [
  entry('PENDING', '待结算', 'warning'),
  entry('CALCULATED', '已计算', 'processing'),
  entry('CONFIRMED', '已确认', 'processing'),
  entry('PAID', '已结算', 'success'),
  entry('BLOCKED', '差异阻断', 'warning', '有未处置差异，处置完才能继续')
]

/** 分账/分润状态。 */
export const SPLIT_STATUS: Dict = [
  entry('PENDING', '待分账', 'warning'),
  entry('PROCESSING', '分账中', 'processing'),
  entry('DONE', '已分账', 'success'),
  entry('FAILED', '分账失败', 'error')
]

/** 发票状态。 */
export const INVOICE_STATUS: Dict = [
  entry('DRAFT', '草稿', 'default'),
  entry('APPLIED', '已申请', 'processing'),
  entry('ISSUED', '已开票', 'success'),
  entry('VOIDED', '已作废', 'default'),
  entry('REISSUED', '已重开', 'success')
]

/** 保证金状态。 */
export const DEPOSIT_STATUS: Dict = [
  entry('UNPAID', '待缴纳', 'warning'),
  entry('PAID', '已缴纳', 'success'),
  entry('FROZEN', '已冻结', 'warning', '发生风险事件时冻结，抵扣前不可退'),
  entry('DEDUCTED', '已抵扣', 'default'),
  entry('REFUNDED', '已退还', 'default')
]

/** 租户套餐与类型（出现在租户生命周期页，原作直出英文码）。 */
export const SAAS_PLAN: Dict = [
  entry('PLAN_TRIAL', '试用版', 'processing', '试用期内功能受限，到期自动降级'),
  entry('PLAN_STD', '标准版', 'default'),
  entry('PLAN_PRO', '专业版', 'default'),
  entry('PLAN_ENT', '企业版', 'default')
]

/** 租户类型。 */
export const TENANT_TYPE: Dict = [
  entry('SERVICE_PROVIDER', '服务商', 'default'),
  entry('MERCHANT', '商户', 'default'),
  entry('DIRECT_MERCHANT', '直连商户', 'default'),
  entry('PLATFORM', '平台', 'default')
]

/** 租户生命周期阶段。 */
export const TENANT_STAGE: Dict = [
  entry('TRIAL', '试用中', 'processing'),
  entry('ACTIVE', '正常', 'success'),
  entry('ARREARS', '欠费', 'warning'),
  entry('SUSPENDED', '已停机', 'error'),
  entry('TERMINATED', '已终止', 'default')
]

/**
 * 异常池类型。
 *
 * 原 fixtures 把 `status`（UNKNOWN/PROCESSING）直接写进了 `pool_type`，
 * 导致"池类型"列显示的是状态码 —— 既是数据错位，也让页面无法解释"这笔为什么在池子里"。
 * 池类型回答的是"成因"，状态回答的是"处理到哪一步"，两者不能互用。
 */
export const ABNORMAL_POOL_TYPE: Dict = [
  entry('UNKNOWN_STATE', '未知态待收敛', 'warning', '渠道未给终态，需按查单梯度收敛'),
  entry('TIMEOUT', '超时未回执', 'warning', '超过约定时间未收到渠道回执'),
  entry('AMOUNT_DIFF', '金额不符', 'error', '回调金额与下单金额不一致'),
  entry('DUPLICATE', '重复支付', 'error', '同一订单多次成功，需退款冲正'),
  entry('MANUAL', '人工转入', 'default', '运营手工转入待核查')
]

/** 异常池状态。 */
export const ABNORMAL_STATUS: Dict = [
  entry('PENDING', '待处置', 'warning'),
  entry('PROCESSING', '处置中', 'processing'),
  entry('RESOLVED', '已处置', 'success'),
  entry('CLOSED', '已关闭', 'default'),
  entry('UNKNOWN', '结果未知', 'warning', '仍在收敛中，不得判失败')
]

/**
 * 商户进件入口方式。
 *
 * `INDIRECT` = 间连（通过服务商进件），`DIRECT` = 直连（商户自己与渠道签）。
 * 这个区别决定「谁能看到这笔商户」——直连商家的归属服务商固定为 0，
 * 对服务商完全不可见，所以入口方式不是一个技术标签，而是数据可见性的分界线。
 */
export const ENTRY_MODE: Dict = [
  entry('INDIRECT', '间连（经服务商）', 'default', '由服务商代客进件，服务商可见'),
  entry('DIRECT', '直连（商户自签）', 'default', '商户直接与渠道签约，归属服务商为 0')
]

/** 风险等级。 */
export const RISK_LEVEL: Dict = [
  entry('LOW', '低风险', 'success'),
  entry('MEDIUM', '中风险', 'warning'),
  entry('HIGH', '高风险', 'error'),
  entry('PROHIBITED', '禁入', 'error', '命中禁入名单，不允许进件')
]

/** 商户一级类目（父类目）：码上码，与具体经营类目不是一回事。 */
export const PARENT_CATEGORY: Dict = [
  entry('LIFE', '生活服务', 'default'),
  entry('RETAIL', '零售消费', 'default'),
  entry('RISK', '风险行业', 'warning', '需额外材料与更高费率'),
  entry('BANNED', '禁入行业', 'error', '监管明确禁入，进件直接拒绝')
]

/** 支付场景 / 交易方式（渠道能力矩阵的维度）。 */
export const SCENE_CODE: Dict = [
  entry('NATIVE', '扫码（主扫）', 'default', '商户出示二维码，用户扫'),
  entry('JSAPI', '公众号/小程序支付', 'default'),
  entry('APP', 'APP 支付', 'default'),
  entry('BARCODE', '付款码（被扫）', 'default', '用户出示付款码，商户扫'),
  entry('H5', 'H5 支付（手机网站）', 'default'),
  entry('MINIPROGRAM', '小程序支付', 'default'),
  entry('FACE', '刷脸支付', 'default'),
  entry('COMBINE', '合单支付', 'default', '多笔订单合并一次支付'),
  entry('SPLIT', '分账', 'default', '支付后按规则拆分资金')
]

/** 开放应用健康度（Webhook 投递情况）。 */
export const APP_HEALTH: Dict = [
  entry('HEALTHY', '投递正常', 'success', '近期回调全部成功'),
  entry('BACKLOG', '积压中', 'warning', '存在待重试回调，非失败'),
  entry('FAILING', '持续失败', 'error', '连续失败达阈值，需人工介入')
]

/** 账户类型。 */
export const ACCOUNT_TYPE: Dict = [
  entry('MERCHANT', '商户账户', 'default'),
  entry('PLATFORM', '平台账户', 'default'),
  entry('SERVICE_PROVIDER', '服务商账户', 'default'),
  entry('CHANNEL', '通道账户', 'default')
]

/** 报送类型（反洗钱等）。 */
export const REPORT_TYPE: Dict = [
  entry('AML', '反洗钱报送', 'warning', '大额与可疑交易按监管要求报送'),
  entry('LARGE_AMOUNT', '大额交易报送', 'default'),
  entry('SUSPICIOUS', '可疑交易报送', 'warning')
]

/** 审批业务类型（审批中心的 RATE/LIMIT/REFUND）。 */
export const APPROVAL_BIZ: Dict = [
  entry('RATE', '费率变更', 'default'),
  entry('LIMIT', '限额调整', 'default'),
  entry('REFUND', '退款申请', 'default'),
  entry('CHANNEL', '渠道变更', 'default'),
  entry('PAYOUT', '划付复核', 'warning')
]

/** 套餐档位（租户套餐）。 */
export const PLAN_TIER: Dict = [
  entry('STANDARD', '标准版', 'default'),
  entry('PRO', '专业版', 'default'),
  entry('TRIAL', '试用版', 'processing', '功能受限，到期降级'),
  entry('ENTERPRISE', '企业版', 'default')
]
