import { entry, type Dict } from './types'

/**
 * 定时任务与作业相关枚举（需求 §15.4 的 T-* 体系）。
 *
 * 任务定义页原来直出 `UNIQUE_FUND_DUTY` 这种码。任务是运营每天要看的东西，
 * 而"资金唯一性校验"和 `UNIQUE_FUND_DUTY` 之间没有任何可猜的联系。
 */

/**
 * 标准任务码（节选 40 项里当前已落地的部分）。
 *
 * 命名规律：`T-` 前缀 + 分类缩写。`remark` 写"这个任务漏跑会怎样"——
 * 值班时最需要回答的就是这个问题，而不是"它叫什么"。
 */
export const JOB_CODE: Dict = [
  entry('UNIQUE_FUND_DUTY', '资金唯一性校验', 'default', '漏跑会出现重复记账，需每日必跑'),
  entry('RECON_DAILY', '每日对账', 'default', '漏跑则差异池不更新，结算会被阻断'),
  entry('SETTLE_GENERATE', '结算单生成', 'default'),
  entry('PROFIT_SETTLE', '分润结算', 'default'),
  entry('PAYOUT_SUBMIT', '划付提交', 'default', '需双人复核后由本任务提交银行'),
  entry('QUOTA_RESET', '额度重置', 'default', '每日 00:00 重置日额度'),
  entry('SOURCE_HEALTH', '号源健康巡检', 'default'),
  entry('RISK_INSPECT', '风险巡检', 'default'),
  entry('CERT_EXPIRE_SCAN', '证书到期扫描', 'default', '到期前 30/15/7 天预警'),
  entry('ARREAR_SWEEP', '欠费扫描', 'default', '驱动停机六态'),
  entry('EXPORT_CLEANUP', '导出文件清理', 'default'),
  entry('LOG_ARCHIVE', '日志归档', 'default'),
  entry('APPROVAL_TIMEOUT', '审批超时提醒', 'default'),
  entry('NOTIFY_DISPATCH', '通知派发', 'default')
]

/** 任务运行状态。 */
export const JOB_RUN_STATUS: Dict = [
  entry('PENDING', '排队中', 'processing'),
  entry('RUNNING', '运行中', 'processing'),
  entry('SUCCESS', '成功', 'success'),
  entry('FAILED', '失败', 'error'),
  entry('TIMEOUT', '超时', 'error'),
  entry('SKIPPED', '已跳过', 'default', '前置条件不满足，按规则跳过'),
  entry('FROZEN', '已冻结', 'warning', '人工冻结，不参与调度')
]

/** 任务触发方式。 */
export const JOB_TRIGGER: Dict = [
  entry('CRON', '定时触发', 'default'),
  entry('MANUAL', '人工触发', 'processing'),
  entry('EVENT', '事件触发', 'default'),
  entry('RETRY', '失败重跑', 'warning')
]

/** 日志类别（13 类日志页的标题来源）。 */
export const LOG_CATEGORY: Dict = [
  entry('OP', '操作日志', 'default', '谁在什么时候做了什么、结果如何'),
  entry('LOGIN', '登录日志', 'default', '谁从哪台设备登录、是否成功'),
  entry('API', '接口调用', 'default', '对外接口的调用与响应'),
  entry('ACCESS', '访问与鉴权', 'default', '越权尝试与权限判定'),
  entry('ROUTE_DECISION', '路由决策', 'default', '一笔交易为什么走这条号源'),
  entry('ACT_AS', '代为操作', 'default', '运维代商户执行的动作'),
  entry('VIEW_AS', '视角切换', 'default', '以他人视角查看的痕迹'),
  entry('EXPORT', '导出审计', 'default', '谁导出了什么数据'),
  entry('CHANNEL', '渠道交互', 'default', '与渠道的请求与回调'),
  entry('CALLBACK', '回调记录', 'default', '渠道异步通知的到达与处理'),
  entry('QUERY', '查单记录', 'default', '未知态交易的查单梯度'),
  entry('JOB', '任务执行', 'default', '定时任务的每次运行'),
  entry('FUND', '资金操作', 'default', '一切动钱的记录')
]

/** 日志结果。 */
export const LOG_RESULT: Dict = [
  entry('SUCCESS', '成功', 'success'),
  entry('FAILED', '失败', 'error'),
  entry('DENIED', '被拒绝', 'warning', '鉴权或校验不通过'),
  entry('UNKNOWN', '未知', 'warning')
]

/**
 * 任务的「唯一职责」标记。
 *
 * 这个码的真实含义是：**该任务在全局不可被替代，且不允许停用**。
 * 原来页面把它显示成 `UNIQUE_FUND_DUTY`，运营看不出"为什么这条不能停"。
 */
export const EXCLUSIVE_DUTY: Dict = [
  entry(
    'UNIQUE_FUND_DUTY',
    '资金唯一性守护（不可停用）',
    'warning',
    '全局唯一负责资金唯一性校验；停用会导致重复记账风险'
  )
]

/**
 * 运行环境。
 *
 * 渠道联调清单会出现 `PROD / SANDBOX / UAT` —— 环境选错会把测试单打到生产上，
 * 所以这个码不仅要中文，`remark` 还要把"打到哪"说清楚。
 */
export const ENV_CODE: Dict = [
  entry('PROD', '生产环境', 'error', '真实资金、真实渠道，误操作不可回滚'),
  entry('SANDBOX', '沙箱环境', 'default', '渠道提供的测试环境，不产生真实资金'),
  entry('UAT', '验收环境', 'warning', '准生产，需用真实资料但资金不结算'),
  entry('DEV', '开发环境', 'default')
]

/**
 * 商户资质类型。
 *
 * `ICP / EDI` 这类行业缩写**保留原样**是刻意的 —— 它们是监管口径的正式名称，
 * 翻译成中文反而无法与备案文件对应。所以这里给中文名但保留缩写并列。
 */
export const QUALIFICATION_TYPE: Dict = [
  entry('ICP', 'ICP 备案', 'default', '网站/应用经营许可备案，监管要求项'),
  entry('EDI', 'EDI 许可证', 'default', '在线数据处理与交易处理业务许可'),
  entry('BUSINESS_LICENSE', '营业执照', 'default'),
  entry('FOOD_LICENSE', '食品经营许可证', 'default'),
  entry('PAYMENT_LICENSE', '支付业务许可证', 'default')
]


/**
 * 收款码类型（固定码 / 动态码）。
 *
 * 两者的差别不只是"扫一下"：
 * - 固定码贴在收银台，一个码对应一个门店/收银点，长期有效
 * - 动态码按单生成，金额由订单决定，用完即失效
 * 收银台选错类型会出现"顾客扫了固定码却按订单金额扣款"这类对不上账的问题，
 * 所以字典里把差别写进备注，表单里也要给一句提示。
 */
export const QRCODE_TYPE: Dict = [
  entry('FIXED', '固定码', 'default', '贴码/立牌，长期有效；金额由顾客输入'),
  entry('DYNAMIC', '动态码', 'default', '按单生成，金额由订单决定，用完即失效')
]

/**
 * 收款码状态。
 *
 * 「停用」与「失效」是两件事：
 * - 停用 = 人工操作（撤下贴码），可恢复
 * - 失效 = 动态码超过有效期（系统行为），不可恢复，只能重新生成
 */
export const QRCODE_STATUS: Dict = [
  entry('ACTIVE', '启用中', 'success', '可正常收款'),
  entry('DISABLED', '已停用', 'default', '人工停用，可重新启用'),
  entry('EXPIRED', '已失效', 'default', '动态码超过有效期，需重新生成'),
  entry('PENDING', '待激活', 'warning', '已生成但未绑定号源，暂时无法收款')
]

/**
 * 白标域名状态。
 *
 * 「待验证」是白标特有的：域名解析到平台后，必须能读到平台下发的 TXT 记录
 * 才证明域名归属，未验证的域名不能对外提供服务（否则任何人填一个域名都能用）。
 */
export const WHITELABEL_STATUS: Dict = [
  entry('PENDING', '待验证', 'warning', '尚未读到 TXT 记录，域名归属未确认'),
  entry('ACTIVE', '已启用', 'success', '验证通过，可作为白标域名对外访问'),
  entry('FAILED', '验证失败', 'error', '未读到 TXT 记录，请检查 DNS 解析'),
  entry('DISABLED', '已停用', 'default', '人工停用，不对外服务')
]
