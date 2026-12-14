/**
 * 直连商户建档五步的元数据（需求 §7.1.1 原表逐条落字）。
 *
 * 为什么把"缺失后果"单独做成字段而不是写在说明里：运营在某一屏只看到一个步骤，
 * 看不到后果就会觉得"这步可以先跳过"。后果必须与该步同时出现，跳步的念头才立不住。
 *
 * 顺序固定为 建档 → 渠道签约 → 独立结算 → 能力开通 → 账号初始化。
 * 直连**没有服务商、没有号源、没有子商户号**，所以不能套用间连的进件七步。
 */
export type DmStepCode = 'archive' | 'sign' | 'settle' | 'capability' | 'admin'

export interface DmStepMeta {
  readonly code: DmStepCode
  readonly no: number
  readonly label: string
  /** 需求原表的"必填 / 动作"列。 */
  readonly requirement: string
  /** 需求原表的"缺失后果"列，一字不改地抄进界面。 */
  readonly consequence: string
}

export const DM_STEPS: readonly DmStepMeta[] = [
  {
    code: 'archive',
    no: 1,
    label: '建档',
    requirement:
      '主体名称、统一社会信用代码、法人、联系人、经营类目、结算账户（须验真）、归属标识固定 0',
    consequence: '无档案无法签约'
  },
  {
    code: 'sign',
    no: 2,
    label: '渠道签约',
    requirement: '自有商户号、协议版本、签约主体、生效期；不是子商户号报备',
    consequence: '有档案也发不出交易'
  },
  {
    code: 'settle',
    no: 3,
    label: '独立结算配置',
    requirement: '结算周期、结算账户、发票信息、保证金（如需）',
    consequence: '能收款不能结算'
  },
  {
    code: 'capability',
    no: 4,
    label: '能力开通',
    requirement: '合单（四前置）、分账（须协议明确）、退款、对账',
    consequence: '对应能力不可用'
  },
  {
    code: 'admin',
    no: 5,
    label: '账号初始化',
    requirement: '建管理员 + 授 DIRECT_MERCHANT 数据域（§3.11.6）',
    consequence: '无人可登录'
  }
]

/** 已完成步骤集合 → 可进入的最大步号。**不跳步**：只能进到"第一个未完成步"。 */
export function reachableStep(done: readonly DmStepCode[]): number {
  const finished = new Set(done)
  for (const step of DM_STEPS) {
    if (!finished.has(step.code)) return step.no
  }
  return DM_STEPS.length + 1
}

/** 某一步被跳过的真实原因；返回空串表示可以进入。 */
export function stepBlockReason(code: DmStepCode, done: readonly DmStepCode[]): string {
  const index = DM_STEPS.findIndex((step) => step.code === code)
  if (index <= 0) return ''
  const missing = DM_STEPS.slice(0, index).filter((step) => !done.includes(step.code))
  if (missing.length === 0) return ''
  return `第 ${missing.map((step) => step.no).join('、')} 步（${missing
    .map((step) => step.label)
    .join('、')}）尚未完成，不能进入「${DM_STEPS[index]?.label ?? ''}」。`
}

export type DmStepMark = 'done' | 'current' | 'todo'

/** A-01-g：步骤态不得只靠颜色，用字符形状 + 序号双通道。 */
export const DM_STEP_MARK: Readonly<Record<DmStepMark, string>> = {
  done: '✓',
  current: '●',
  todo: '○'
}

export function stepMark(state: DmStepMark): string {
  return DM_STEP_MARK[state]
}
