/**
 * 自助试用与转正的**唯一口径**（需求 §5.1.1）。
 *
 * 为什么放在 shared 而不是某一端：
 * 「试用期 30 天」「到期前 7 天提醒」「转正四项缺一不可」三条规则**同时**被
 * 平台端（商务看试用租户）与服务商端（自助注册、试用状态页）使用。
 * 若两端各写一份，改期时必然只改一边——玩家看到 "还剩 6 天"、平台看到 "还剩 13 天"，
 * 这种不一致的代价是转正谈判时双方各拿一个数字。
 *
 * 这些是**对外承诺**，不是可随手调的展示参数：
 * - 30 个自然日：统一配置，不得逐户手工改；
 * - 试用期**不能收真钱**：只开沙箱与平台测试号源。未签约主体的真实收单会产生
 *   "钱到了但没有合同依据"的结算难题——不结则商户投诉，结则等于无合同放款。
 */

/** 试用期时长（自然日）。统一配置，不逐户改。 */
export const TRIAL_DAYS = 30

/** 到期前多少天开始提醒转正。 */
export const TRIAL_REMIND_DAYS = 7

/** 试用期能力边界：不含这三项。 */
export const TRIAL_EXCLUDED = ['分账', '白标', '批量导出'] as const

/** 转正四项；缺一不可（§5.1.1「试用期能否转正式号源」）。 */
export interface TrialConvertRequirements {
  readonly contract: boolean
  readonly rate_confirm: boolean
  readonly deposit_rule: boolean
  readonly kyc_passed: boolean
}

/**
 * 剩余天数（向上取整到自然日）。
 *
 * 服务端下发 `remaining_days` 时以服务端为准；本函数只用于"手上只有到期时间"的场景，
 * 例如运营在列表里按到期时间粗算。到期或已过期一律返回 0，不返回负数——
 * 负数在界面上会变成"还剩 -3 天"，读起来像系统算错了。
 */
export function trialRemainingDays(expireAt: string, now: Date = new Date()): number {
  const end = new Date(expireAt).getTime()
  if (Number.isNaN(end)) return 0
  return Math.max(0, Math.ceil((end - now.getTime()) / 86_400_000))
}

/** 是否进入提醒窗口（到期前 7 天内，含已到期）。 */
export function shouldRemindConvert(remainingDays: number): boolean {
  return remainingDays <= TRIAL_REMIND_DAYS
}

/** 转正四项是否齐备。 */
export function canConvertToPaid(value: TrialConvertRequirements): boolean {
  return value.contract && value.rate_confirm && value.deposit_rule && value.kyc_passed
}

/**
 * 转正缺口的中文清单。
 *
 * 必须逐项列出而不是一句"材料未齐"：服务商要知道去补哪一份，
 * 合并成一句话会让它反复来问，也让"还差什么"变成猜谜。
 */
export function convertGaps(value: TrialConvertRequirements): readonly string[] {
  const gaps: string[] = []
  if (!value.contract) gaps.push('合同未生效')
  if (!value.rate_confirm) gaps.push('费率确认书未生效')
  if (!value.deposit_rule) gaps.push('保证金规则未配置')
  if (!value.kyc_passed) gaps.push('主体尽调未通过')
  return gaps
}
