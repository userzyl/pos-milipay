/**
 * 费率与分润的**纯函数口径**（需求 §1.2、§5.3、§5.7）。
 *
 * 为什么单独一个文件：
 * - 恒等式与逐级递减是**业务规则**，既要在服务端（fixtures handler）拒绝，
 *   也要在界面上实时提示「还差多少 bp」「最大可设多少」；
 * - 若两处各写一遍，界面上通过了、服务端拒绝，用户会以为系统坏了。
 *
 * 单位一律 `bp`（万分比整数）。**不做任何浮点运算**：0.38% = 38bp 全程是整数。
 */

/** 费率构成：等号左边是商户费率，右边三项相加。 */
export interface RateIdentityInput {
  /** 商户费率（bp），等号左边。 */
  readonly mch_rate_bp: number
  /** 通道成本（bp），仅平台可见。 */
  readonly cost_bp: number
  /** 服务商分润（bp）。 */
  readonly sp_profit_bp: number
  /** 平台留存（bp）；不单独配置，由前三项推导，但界面要显示推导结果。 */
  readonly platform_keep_bp: number
}

export interface RateIdentityResult {
  /** 右边三项之和。 */
  readonly composed_bp: number
  /** 左边 − 右边；0 表示恒等式成立，正数表示留存多算了，负数表示缺口。 */
  readonly gap_bp: number
  readonly holds: boolean
  /**
   * 平台留存的**真实推导值** = 商户费率 − 成本 − 服务商分润。
   * 它才是落库值；`platform_keep_bp` 只是"配置上写着的"，两者不等时以推导值为准。
   */
  readonly derived_keep_bp: number
  /** 拒绝原因；`holds` 为 true 时为空串。 */
  readonly reason: string
}

/**
 * 恒等式校验：`商户费率 = 通道成本 + 服务商分润 + 平台留存`。
 *
 * 判定顺序**不可调换**，因为三件事的处理动作完全不同：
 * 1. 先看成本：费率低于成本 → 平台亏钱，须走商务（§5.7.6 验收第 1 条原话）；
 * 2. 再看留存是否被单独调高：留存是推导量，写高了会出现"式子平但钱不翼而飞"；
 * 3. 最后才看式子平不平。
 *
 * 1、2 必须放在"gap === 0 就算通过"之前，因为**恒等式可以同时成立且业务上非法**：
 * 费率 18bp、成本 20bp、分润 15bp、留存 −17bp —— 18 = 20 + 15 − 17 是平的，
 * 但留存为负意味着做一单亏一单。只判 `gap === 0` 会把这个组合放过去。
 */
export function checkRateIdentity(input: RateIdentityInput): RateIdentityResult {
  const composed = input.cost_bp + input.sp_profit_bp + input.platform_keep_bp
  const derivedKeep = input.mch_rate_bp - input.cost_bp - input.sp_profit_bp
  const gap = input.mch_rate_bp - composed

  // ① 费率低于通道成本：无论式子平不平，平台都在亏钱。
  if (input.mch_rate_bp < input.cost_bp) {
    return {
      composed_bp: composed,
      gap_bp: gap,
      holds: false,
      derived_keep_bp: derivedKeep,
      reason:
        `商户费率 ${formatBp(input.mch_rate_bp)} 低于号源最低成本 ${formatBp(input.cost_bp)}，` +
        '平台会亏钱，请联系平台商务'
    }
  }

  // ② 留存放不平：留存是推导量（= 费率 − 成本 − 分润），不是可独立配置的量。
  //
  // 这里必须同时说两件事：**还差多少**（式子层面）与**留存的应有值**（口径层面）。
  // 只说"还差 0.01%"会让用户去改成本；只说"留存不能单独调高"会让用户不知道差多少。
  if (gap < 0) {
    return {
      composed_bp: composed,
      gap_bp: gap,
      holds: false,
      derived_keep_bp: derivedKeep,
      reason:
        `恒等式不成立：${formatBp(input.mch_rate_bp)} ≠ 成本 ${formatBp(input.cost_bp)} + ` +
        `分润 ${formatBp(input.sp_profit_bp)} + 留存 ${formatBp(input.platform_keep_bp)}，` +
        `还差 ${formatBp(-gap)}；平台留存由前三项推导，` +
        `当前写 ${formatBp(input.platform_keep_bp)}、应为 ${formatBp(derivedKeep)}，不能单独调高`
    }
  }

  if (gap === 0) {
    return {
      composed_bp: composed,
      gap_bp: 0,
      holds: true,
      derived_keep_bp: derivedKeep,
      reason: ''
    }
  }

  // ③ 留存被调低：多出的部分无处归属，同样不允许（钱不能凭空多出来）。
  return {
    composed_bp: composed,
    gap_bp: gap,
    holds: false,
    derived_keep_bp: derivedKeep,
    reason:
      `恒等式不成立：${formatBp(input.mch_rate_bp)} ≠ 成本 ${formatBp(input.cost_bp)} + ` +
      `分润 ${formatBp(input.sp_profit_bp)} + 留存 ${formatBp(input.platform_keep_bp)}，` +
      `多出 ${formatBp(gap)} 无处归属；平台留存应为 ${formatBp(derivedKeep)}，不能单独调低`
  }
}

/** bp → 百分比串（38 → "0.38%"）。整数运算：38/100 的整数商与余数拼接。 */
export function formatBp(bp: number): string {
  const negative = bp < 0
  const abs = Math.abs(Math.trunc(bp))
  const integer = Math.trunc(abs / 100)
  const fraction = abs % 100
  return `${negative ? '-' : ''}${integer}.${String(fraction).padStart(2, '0')}%`
}

// ------------------------------------------------------------------ 代理分润

/** 代理层级；第 4 级提交即拒绝（§5.3 硬约束 3 级）。 */
export type AgentLevel = 2 | 3 | 4

export interface AgentProfitRule {
  readonly agent_no: string
  readonly agent_name: string
  readonly level: AgentLevel
  readonly profit_bp: number
  /** 上级代理编号；level 2 的上级是服务商（`null`）。 */
  readonly parent_agent_no: string | null
}

export interface AgentChainViolation {
  readonly agent_no: string
  readonly code: 'LEVEL_EXCEED' | 'INVERSION' | 'SUM_EXCEED'
  readonly message: string
}

export interface AgentChainResult {
  readonly ok: boolean
  readonly violations: readonly AgentChainViolation[]
  readonly allocated_bp: number
  readonly remain_bp: number
  /** 超限时保存按钮旁要显示"最大可设 X"（§5.7.4 实时校验）。 */
  readonly max_allowed_bp: number
}

/**
 * 代理分润链校验，四条规则**全部来自需求原文**：
 *
 * 1. 第 4 级提交即拒绝，且不提供"只读展示"后门（§5.7.4 层级）；
 * 2. 下级比例 ≤ 上级比例；**相等允许，倒挂拒绝**（§5.7.4 逐级递减）；
 * 3. 各级合计 ≤ 服务商应得比例；**超出即拒绝保存，不是保存后再扣减**（合计上限）；
 * 4. 服务商应得是第 2 级的上级，所以 level 2 也要与 `sp_profit_bp` 比较。
 *
 * 注意"逐级递减"比较的是**紧邻上级**，不是"所有上级里的最大值"：
 * 2 级 15bp → 3 级 12bp → 4 级 12bp 时，4 级与 3 级相等是允许的。
 */
export function checkAgentChain(
  rules: readonly AgentProfitRule[],
  spProfitBp: number
): AgentChainResult {
  const violations: AgentChainViolation[] = []

  const levelExceed = rules.filter((rule) => rule.level > 3)
  for (const rule of levelExceed) {
    violations.push({
      agent_no: rule.agent_no,
      code: 'LEVEL_EXCEED',
      message: `${rule.agent_name} 处于第 ${rule.level} 级：平台硬约束 3 级，第 4 级提交即拒绝`
    })
  }

  const byNo = new Map(rules.map((rule) => [rule.agent_no, rule]))
  const inversion: AgentChainViolation[] = []
  for (const rule of rules) {
    if (rule.level > 3) continue
    const parentBp =
      rule.parent_agent_no === null ? spProfitBp : (byNo.get(rule.parent_agent_no)?.profit_bp ?? 0)
    const parentLabel = rule.parent_agent_no === null ? '服务商应得' : '上级代理'
    if (rule.profit_bp > parentBp) {
      inversion.push({
        agent_no: rule.agent_no,
        code: 'INVERSION',
        message:
          `${rule.agent_name} 设 ${formatBp(rule.profit_bp)}，高于${parentLabel} ` +
          `${formatBp(parentBp)}；下级不得超过上级（相等允许、倒挂拒绝）`
      })
    }
  }
  violations.push(...inversion)

  const allocated = rules.reduce((sum, rule) => sum + rule.profit_bp, 0)
  const sumExceed = allocated > spProfitBp
  if (sumExceed) {
    violations.push({
      agent_no: '',
      code: 'SUM_EXCEED',
      message:
        `各级合计 ${formatBp(allocated)} 超过服务商应得 ${formatBp(spProfitBp)}，` +
        `超出 ${formatBp(allocated - spProfitBp)}；超出即拒绝保存，不做保存后扣减`
    })
  }

  return {
    ok: violations.length === 0,
    violations,
    allocated_bp: allocated,
    remain_bp: Math.max(0, spProfitBp - allocated),
    max_allowed_bp: sumExceed ? spProfitBp : spProfitBp - allocated
  }
}
