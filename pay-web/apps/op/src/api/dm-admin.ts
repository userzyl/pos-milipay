import { http } from './instance'

/**
 * 直连商户写操作（需求 §7.1，P-OP-04）。
 *
 * 后端真实契约（已实测，2026-12）：
 * - POST /v1/admin/dm/create      建档（后端四合一，见文件末尾缺口说明）
 * - POST /v1/admin/dm/update      改通用字段
 * - POST /v1/admin/dm/status      停用/清退/注销**作业单**（DeactivationAdminController.OpenRequest）
 * - POST /v1/admin/dm/close       注销前置校验
 *
 * 后端**没有** dm/sign、dm/settle-config、dm/capability、dm/init-admin、
 * dm/recover、dm/deactivate-readiness。按 L3515「不可用即不显示」，这些能力与
 * 对应 UI 步骤/按钮均已收敛；组件文件保留备将来后端补齐，但本模块不再暴露
 * 会发往不存在端点的函数——保留可调用的死接口迟早会被误接回去。
 *
 * 三条硬规则不因收敛而放宽：
 * 1. 归属标识固定为 0（哨兵值，禁空），服务商视图永远查不到；
 * 2. 不允许"先开通后补签约"——后端建档即四合一，前端不得伪造后续步骤已成功；
 * 3. 主体信息只能通过平台审批改，直连商户自己也不能改。
 */

/** 归属标识哨兵值：直连商户恒为 0，禁空、禁非 0。 */
export const DIRECT_OWNER_SENTINEL = 0

/**
 * 校验归属标识。
 *
 * 为什么单独抽一个函数：这个值一旦被写成非 0，直连商户就会出现在
 * 某服务商的视图里，等于把直连主体挂到了服务商名下——结算主体与
 * 合规责任都会错配，而且极难事后发现。
 */
export function checkOwnerSentinel(value: unknown): { ok: boolean; reason: string } {
  if (value === null || value === undefined) {
    return { ok: false, reason: '归属标识不能为空（直连必须为 0）' }
  }
  /**
   * 空串必须单独挡掉：`Number('') === 0`，若只做数值比较，
   * 一个"没填"的表单值会被判为合法的 0——这正是"禁空"要防的情况。
   */
  if (typeof value === 'string' && value.trim() === '') {
    return { ok: false, reason: '归属标识不能为空（直连必须为 0）' }
  }
  if (Number(value) !== DIRECT_OWNER_SENTINEL) {
    return { ok: false, reason: `归属标识必须为 0，当前为 ${String(value)}` }
  }
  return { ok: true, reason: '归属标识正确（0）' }
}

// ---------------------------------------------------------------- ① 建档

export interface DmCreatePayload {
  /**
   * 归属服务商标识：**必须显式申报为 0，不允许省略**。
   *
   * 类型写成字面量 `0` 而不是 `number`，是为了让"传非 0"在编译期就写不出来。
   * 为什么不给它默认值：默认值会让"忘了传"和"传了 0"在服务端不可区分——
   * 而这两件事的合规含义完全相反（未申报 vs 已断言无服务商归属）。
   * 服务端也按同一口径断言：缺省即拒绝（见 fixtures/dm-admin.ts）。
   */
  readonly owner_sp_no: 0
  readonly mch_name: string
  readonly license_no: string
  readonly legal_name: string
  readonly legal_id_mask: string
  readonly contact_name: string
  readonly contact_mobile: string
  readonly category_code: string
  /** 结算账户必须验真后才允许提交。 */
  readonly settle_account_name: string
  readonly settle_account_mask: string
  readonly bank_name: string
}

export interface DmCreateResult {
  readonly mch_no: string
  readonly tenant_id: string
  /** 建档完成但未签约：状态是 `PENDING_SIGN`，不是 `ACTIVE`。 */
  readonly status: string
  readonly next_step: string
}

export function createDirectMerchant(
  payload: DmCreatePayload,
  idempotencyKey: string
): Promise<DmCreateResult> {
  return http.post<DmCreateResult>('/v1/admin/dm/create', payload, { idempotencyKey })
}

// ---------------------------------------------------------------- 合单四前置（纯规则，无端点）

/** 合单四前置：任一不满足不得开启。 */
export interface CombinePreconditions {
  readonly protocol_signed: boolean
  readonly channel_supports: boolean
  readonly risk_clear: boolean
  readonly settle_configured: boolean
}

export function combineReady(value: CombinePreconditions): boolean {
  return (
    value.protocol_signed && value.channel_supports && value.risk_clear && value.settle_configured
  )
}

export function combineGaps(value: CombinePreconditions): readonly string[] {
  const gaps: string[] = []
  if (!value.protocol_signed) gaps.push('渠道协议未签')
  if (!value.channel_supports) gaps.push('渠道不支持合单')
  if (!value.risk_clear) gaps.push('风控有限制新增')
  if (!value.settle_configured) gaps.push('独立结算未配置')
  return gaps
}

// ---------------------------------------------------------------- 编辑

/**
 * 可改与不可改的分界（需求 §7.1.3）。
 *
 * - 通用字段（简称/联系人/电话/地址/备注）：直接改，留痕；
 * - 主体信息：平台审批后改，**直连商户不得自助改**；
 * - 结算账户：走五项验真 + T+1 生效，变更当日划付仍用旧账户；
 * - 渠道签约商户号：**换号 = 重新签约**，不允许原地改（历史交易按原号追溯）；
 * - 费率：走 §5.7 调价流程。
 */
export type DmEditableField = 'common' | 'subject' | 'settle_account' | 'channel_sign' | 'rate'

export function editPolicy(field: DmEditableField): {
  readonly directEdit: boolean
  readonly requiresApproval: boolean
  readonly note: string
} {
  switch (field) {
    case 'common':
      return { directEdit: true, requiresApproval: false, note: '直接修改，留痕' }
    case 'subject':
      return {
        directEdit: false,
        requiresApproval: true,
        note: '主体信息只能平台审批后改；直连商户自助改会被拒，防换主体套用原协议'
      }
    case 'settle_account':
      return {
        directEdit: false,
        requiresApproval: true,
        note: '走五项验真 + T+1 生效；变更当日划付仍用旧账户'
      }
    case 'channel_sign':
      return {
        directEdit: false,
        requiresApproval: true,
        note: '换商户号 = 重新签约，不允许原地改；历史交易按原商户号追溯'
      }
    case 'rate':
      return {
        directEdit: false,
        requiresApproval: true,
        note: '费率走 §5.7 调价流程（试算→校验→审批→生效→快照）'
      }
  }
}

/** 后端 `UpdateRequest` 仅接受通用字段；路径已对齐真实端点，载荷沿用页面已有形状。 */
export interface DmUpdatePayload {
  readonly mch_no: string
  readonly short_name?: string
  readonly contact_name?: string
  readonly contact_mobile?: string
  readonly address?: string
  readonly remark?: string
}

export function updateDirectCommon(
  payload: DmUpdatePayload,
  idempotencyKey: string
): Promise<{ mch_no: string; note: string }> {
  // 原 /v1/admin/dm/update-common 在后端不存在（实测 DirectMerchantAdminController:90）。
  return http.post('/v1/admin/dm/update', payload, { idempotencyKey })
}

// ---------------------------------------------------------------- 停用 / 注销

/**
 * 停用前置：**必须同时关闭合单**，并逐笔处理在途合单与部分退款（§7.1.4）。
 *
 * 只停主体不停合单，已合单的交易仍会继续产生分账，停用后无人处理，形成挂账。
 * 后端 dm/status 也按同一口径硬拦，前端不能把"能点"当成"能成功"。
 */
export interface DmDeactivateReadiness {
  readonly combine_enabled: boolean
  readonly in_transit_combine_count: number
  readonly open_refund_count: number
}

export function deactivateBlockers(value: DmDeactivateReadiness): readonly string[] {
  const blockers: string[] = []
  if (value.combine_enabled) blockers.push('合单能力仍开启，必须先在能力配置里关闭')
  if (value.in_transit_combine_count > 0) {
    blockers.push(`在途合单 ${value.in_transit_combine_count} 笔未处理`)
  }
  if (value.open_refund_count > 0) {
    blockers.push(`未结退款 ${value.open_refund_count} 笔未处理`)
  }
  return blockers
}

/**
 * 前置读取视图类型。后端目前**没有** dm/deactivate-readiness 端点，
 * 所以本模块不再暴露 fetch 函数，页面也不渲染读取态；类型与组件文件保留，
 * 待后端补齐端点后再接回，避免用页面猜测代替服务端事实。
 */
export interface DmDeactivateReadinessView extends DmDeactivateReadiness {
  readonly mch_no: string
  readonly in_transit_amount_display: string
}

/** 后端 `DeactivationAdminController.OpenRequest.deactivate_type` 允许值。 */
export type DmDeactivateType = 'SUSPEND' | 'CLEAR' | 'CANCEL'

/**
 * 停用作业单载荷：字段与 DeactivationAdminController.OpenRequest 一一对应。
 *
 * 注意语义：dm/status **只开作业单**（DRAFT），不是直接改主体状态；
 * 审批通过才改状态。前端回显必须用服务端返回的 note，不得自称"已停用"。
 */
export interface DmStatusOpenPayload {
  readonly subject_type: 'DM'
  readonly deactivate_type: DmDeactivateType
  readonly tenant_id: string
  readonly subject_no: string
  readonly reason_code: string
  readonly reason: string
  readonly approval_no?: string
}

/** 停用原因码：后端要求必填且可归类，发起时按"商户申请"归类。 */
export const DM_SUSPEND_REASON_CODE = 'MERCHANT_APPLY'

export function deactivateDirect(
  payload: DmStatusOpenPayload,
  idempotencyKey: string
): Promise<{ op_no: string; subject_type: string; status: string; note: string }> {
  // 原 /v1/admin/dm/deactivate 不存在；停用走 DeactivationAdminController:130 的作业单端点。
  return http.post('/v1/admin/dm/status', payload, { idempotencyKey })
}

/**
 * 注销前置校验（后端 DirectMerchantAdminController:136）。
 *
 * 后端真实契约：`POST /v1/admin/dm/close?tenant_id=…&mch_no=…`，参数是 **query**，
 * 返回 `DirectView`（不是提交注销）。它只检查"平台可否代发注销申请"（如合单未关即拒），
 * 真正的主体状态变更走 `/v1/admin/dm/status` 的 CANCEL 作业单（见 cancelDirect）。
 *
 * 注意：渠道侧解约证明由商户自行办理并回传，后端 OpenRequest 无该字段；
 * 前端把它作为必填校验 + 并入 CANCEL 作业单的 reason 说明，不伪造后端字段。
 */
export function checkCloseEligibility(
  tenantId: string,
  mchNo: string,
  idempotencyKey: string
): Promise<{ mch_no: string; combine_pay_enabled: boolean }> {
  const query = new URLSearchParams({ tenant_id: tenantId, mch_no: mchNo })
  return http.post(`/v1/admin/dm/close?${query.toString()}`, undefined, { idempotencyKey })
}

/**
 * 提交注销作业单：复用 `/v1/admin/dm/status`，deactivate_type=CANCEL。
 * 后端 DeactivationService.DeactivateType 含 SUSPEND/CLEAR/CANCEL（:30）。
 */
export function cancelDirect(
  input: Omit<DmStatusOpenPayload, 'deactivate_type'>,
  idempotencyKey: string
): Promise<{ op_no: string; subject_type: string; status: string; note: string }> {
  const payload: DmStatusOpenPayload = { ...input, deactivate_type: 'CANCEL' }
  return http.post('/v1/admin/dm/status', payload, { idempotencyKey })
}

/** 删除：**无入口**（需求 §7.1.4 明确"禁止物理删除"）。此处只提供说明文案。 */
export const NO_DELETE_NOTE =
  '直连商户不提供删除入口：主体一旦产生过交易与结算记录，物理删除会破坏账务可追溯性。需要终止合作请走「注销」。'
