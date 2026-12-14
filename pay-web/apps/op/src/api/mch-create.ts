import { http } from './instance'

/**
 * 间连商户建档 —— **只实现 §6.3 七步中的第 ① 步「资料校验」**。
 *
 * ══════════════════════════════════════════════════════════════════════
 * 为什么只做到第 ① 步（这条必须留在代码里，否则后人会以为"忘了做"）
 * ══════════════════════════════════════════════════════════════════════
 * 七步里只有第 ① 步是**平台自己能闭环的**：
 *   ① 资料校验（执照唯一 + 类目禁入）→ 纯本地规则，无需外部依赖。
 *   ② 渠道接口提交 → 需要真实渠道对接；没有对接时"提交成功"只能是伪造。
 *   ③ 生成超管确认二维码 → 需要渠道返回的确认令牌。
 *   ④ 商户扫码实名签约 → 渠道侧完成，平台只能等。
 *   ⑤ 定时轮询审核 → 1–3 个工作日，需渠道查询接口。
 *   ⑥ 下发子商户号 → 渠道返回。
 *   ⑦ 绑定应用标识 → 依赖 ⑥ 的子商户号。
 *
 * 也就是说 ②–⑦ 全部依赖渠道。在没有真实渠道对接的前提下把它们做出来，
 * 产出的是"看起来能走完、实际什么都没发生"的假实现——
 * 比不做更危险：运营会以为商户已经进件成功，真去收款时才发现渠道侧没有这条记录。
 *
 * 因此本模块的边界是：**建档产出草稿（DRAFT），并明确告知后续必须走代客进件七步。**
 * 承接关系：建档（本模块）→ 代客进件（`/partner/applyments` 的七步流程）。
 * ══════════════════════════════════════════════════════════════════════
 */

/** 建档后的状态。草稿：档案已存在但尚未进入渠道流程。 */
export const MCH_CREATE_STATUS = 'DRAFT' as const

/** 第 ① 步必填字段（§6.3 原文：执照/身份证唯一 + 类目非禁入）。 */
export interface MchCreatePayload {
  /** 归属服务商。**间连商户必须有服务商**，与直连固定 0 相反。 */
  readonly sp_no: string
  readonly mch_name: string
  readonly license_no: string
  readonly legal_name: string
  readonly contact_name: string
  readonly contact_mobile: string
  readonly category_code: string
  /**
   * 仅建档不激活：本页只做 §6.3 第 ① 步，必须显式 draft=true；
   * 平台代建（直接激活）需要审批单号 approval_no，否则服务端拒绝。
   */
  readonly draft?: boolean
  /** 平台代建审批单号（直接激活场景必填）。 */
  readonly approval_no?: string
}

export interface MchCreateResult {
  readonly mch_no: string
  readonly tenant_id: string
  readonly apply_no: string
  readonly status: string
  /** 第 ① 步校验结论摘要，逐条列出"查了什么、通过没有"。 */
  readonly checks: readonly { readonly item: string; readonly passed: boolean; readonly note: string }[]
  /** 下一步指引：为什么不能在这里继续。 */
  readonly next_step: string
}

/**
 * 禁入类目（§6.3 ① "类目非禁入"）。
 *
 * 这些是监管明令禁止或需前置审批的类目。**只能拒绝，不能"警告后放行"**：
 * 类目禁入的受理本身就可能构成违规，不是风控偏好问题。
 */
export const FORBIDDEN_CATEGORIES: readonly { code: string; name: string; reason: string }[] = [
  { code: '7995', name: '赌博与博彩', reason: '监管明令禁止，任何渠道不得受理' },
  { code: '7994', name: '虚拟货币交易', reason: '监管明令禁止，含法币与虚拟币兑换' },
  { code: '5967', name: '电话营销/直销', reason: '高风险类目，须持牌且渠道白名单准入' },
  { code: '7273', name: '婚介与交友', reason: '高风险类目，退费纠纷率高，须专项审批' },
  { code: '5933', name: '典当与贵金属', reason: '需前置金融牌照，无牌照不受理' }
]

export function findForbiddenCategory(code: string): { name: string; reason: string } | null {
  const hit = FORBIDDEN_CATEGORIES.find((item) => item.code === code.trim())
  return hit ? { name: hit.name, reason: hit.reason } : null
}

/**
 * 统一社会信用代码格式：18 位，字符集取 `0-9A-Z` 去掉 `I / O / Z / S / V`。
 *
 * 这五个字母是国标排除的（易与 1/0/2/5/U 混淆），但**只适用于登记管理部门码之后的
 * 组织代码段**；实际校验里把整串都排除会误拒大量合法执照（如含 S 的）。
 * 因此这里取更宽松但仍有意义的判定：18 位 `0-9A-Z`。
 * 真正的合法性由服务端调工商接口核验，前端只挡明显错误（长度、非法字符）。
 */
export function isLicenseNoFormat(value: string): boolean {
  return /^[0-9A-Z]{18}$/.test(value.trim().toUpperCase())
}

/**
 * 前端预校验（与服务端同一口径，仅用于提前给出可读原因）。
 *
 * 返回空数组表示可以提交。**不作为放行依据**——最终判定在服务端，
 * 尤其是"同服务商下执照唯一"这种需要全量数据的校验，前端无从判断。
 */
export function precheckMchCreate(payload: MchCreatePayload): readonly string[] {
  const gaps: string[] = []
  if (!payload.sp_no.trim()) gaps.push('归属服务商')
  if (!payload.mch_name.trim()) gaps.push('商户名称')
  if (!payload.license_no.trim()) gaps.push('统一社会信用代码')
  else if (!isLicenseNoFormat(payload.license_no)) {
    gaps.push('统一社会信用代码格式（应为 18 位数字/大写字母）')
  }
  if (!payload.legal_name.trim()) gaps.push('法人姓名')
  if (!payload.contact_name.trim()) gaps.push('联系人')
  if (!payload.contact_mobile.trim()) gaps.push('联系人手机号')
  if (!payload.category_code.trim()) gaps.push('经营类目')
  return gaps
}

export function createMchDraft(
  payload: MchCreatePayload,
  idempotencyKey: string
): Promise<MchCreateResult> {
  return http.post<MchCreateResult>(
    '/v1/admin/mch/create',
    { ...payload, draft: true },
    { idempotencyKey }
  )
}
