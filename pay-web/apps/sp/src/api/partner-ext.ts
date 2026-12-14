import { http } from './instance'

/**
 * 服务商侧 · 与真实后端契约一致的接口声明。
 *
 * 实测来源（后端 java）：
 * - DeactivationAdminController.java:115  POST /v1/partner/merchants/status
 *   OpenRequest 七字段：subject_type / deactivate_type / tenant_id / subject_no /
 *   reason_code / reason / approval_no；语义是「生成停用申请单」，审批前状态不变。
 * - RateAdminController.java:193  POST /v1/partner/rate/self-adjust
 *   SelfAdjustRequest 六字段：mch_tenant_id / mch_no / rate_bp / floor_bp / cap_bp / step_bp。
 *
 * 数据域纪律（需求 §3.9、08 §7 #2）：
 * - 只返回本服务商名下数据；
 * - **不返回通道成本**：费率只给结果值，不给成本构成；
 * - 不返回其他服务商数据。
 *
 * ─────────────────── 后端缺口登记（核验信息，§18.2 L3515）───────────────────
 * 以下 7 个旧调用后端**无等价端点**，已删除；对应视图区块收敛为可归因说明，
 * 不展示伪造数据、不做「点进去 404」：
 *  1. GET  /v1/partner/merchants/deactivate-preview  —— 降级为「申请前人工核对影响面」
 *  2. GET  /v1/partner/qualifications                —— 商户资质台账
 *  3. GET  /v1/partner/source-allocation             —— 服务商号源分配视图
 *  4. GET  /v1/partner/rate                          —— 降级为归因空态 + 表单直填
 *  5. GET  /v1/partner/staff                         —— 子账号列表
 *  6. GET  /v1/partner/roles                         —— 角色列表
 *  7. GET  /v1/partner/channel-auth                  —— 渠道授权状态
 * 原由这些端点给出的合同/区间等值，改由操作者按合同填写，服务端 selfAdjust 再校验。
 */

// ------------------------------------------------------------------ 商户停用申请

/** 服务商侧发起的主体类型固定为商户（后端 openForServiceProvider 只接 MCH）。 */
export const DEACTIVATE_SUBJECT_TYPE = 'MCH' as const
/** 服务商侧只发起「停用」申请单；清退/注销由平台侧走。 */
export const DEACTIVATE_TYPE = 'SUSPEND' as const

/** 停用原因码：后端只校验非空白，这里给出服务商常用的一组供选择。 */
export const DEACTIVATE_REASON_CODES = [
  { code: 'MERCHANT_REQUEST', label: '商户主动申请停止经营' },
  { code: 'LICENSE_INVALID', label: '证照过期或失效' },
  { code: 'RISK_CONTROL', label: '风控合规处置' },
  { code: 'CONTRACT_TERMINATED', label: '合同终止' },
  { code: 'OTHER', label: '其他（须在说明中写清）' }
] as const

/** 停用后仍保留的四项能力（需求 §5.5），人工核对清单用，非接口返回值。 */
export const PRESERVED_ABILITIES = [
  { key: 'REFUND', label: '退款' },
  { key: 'RECON', label: '对账' },
  { key: 'QUERY', label: '查询' },
  { key: 'SETTLE', label: '结算' }
] as const

/** 申请单提交入参（UI 提供项）；七字段 body 由 applyMerchantDeactivate 组装。 */
export interface DeactivateApplyInput {
  readonly tenant_id: string
  readonly mch_no: string
  readonly reason_code: string
  readonly reason: string
  /** 服务商自助发起没有审批单号，传 null（后端允许为空）。 */
  readonly approval_no?: string | null
}

/** OpenRequest 七字段——与后端 record 逐字对齐，body 只发这七个键。 */
export interface DeactivateApplyPayload {
  readonly subject_type: 'MCH'
  readonly deactivate_type: 'SUSPEND'
  readonly tenant_id: string
  readonly subject_no: string
  readonly reason_code: string
  readonly reason: string
  readonly approval_no: string | null
}

/** OrderView（后端 SNAKE_CASE 序列化）中与服务商相关的字段。 */
export interface DeactivateApplyResult {
  readonly op_no: string
  readonly subject_type: string
  readonly deactivate_type: string
  readonly tenant_id: string
  readonly subject_no: string
  readonly stage: number
  readonly status: string
  readonly reason_code: string
  readonly submitter: string
  readonly approver: string | null
  readonly reviewer: string | null
  readonly frozen_at: string | null
  readonly inflight_owner_ok: boolean
  readonly combine_closed: boolean
  readonly settlement_cleared: boolean
  readonly approval_no: string | null
}

/** POST /v1/partner/merchants/status（只生成申请单，审批前商户状态不变）。 */
export function applyMerchantDeactivate(
  input: DeactivateApplyInput,
  idempotencyKey: string
): Promise<DeactivateApplyResult> {
  const payload: DeactivateApplyPayload = {
    subject_type: DEACTIVATE_SUBJECT_TYPE,
    deactivate_type: DEACTIVATE_TYPE,
    tenant_id: input.tenant_id,
    subject_no: input.mch_no,
    reason_code: input.reason_code,
    reason: input.reason,
    approval_no: input.approval_no ?? null
  }
  return http.post<DeactivateApplyResult>('/v1/partner/merchants/status', payload, {
    idempotencyKey
  })
}

// ------------------------------------------------------------------ 商户费率自助调价

/** SelfAdjustRequest 六字段——与后端 record 逐字对齐，body 只发这六个键。 */
export interface PartnerRateAdjustPayload {
  readonly mch_tenant_id: string
  readonly mch_no: string
  readonly rate_bp: number
  readonly floor_bp: number
  readonly cap_bp: number
  readonly step_bp: number
}

/** RateView（后端 SNAKE_CASE 序列化）；不含成本构成。 */
export interface PartnerRateAdjustResult {
  readonly version_no: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly rate_bp: number
  readonly fixed_fee: number
  readonly cap_fee: number | null
  readonly effective_from: string
  readonly status: string
  readonly confirm_doc_ref: string | null
  readonly approved_by: string | null
}

/** POST /v1/partner/rate/self-adjust（区间/步长越界由服务端直接拒绝，不静默截断）。 */
export function adjustPartnerRate(
  payload: PartnerRateAdjustPayload,
  idempotencyKey: string
): Promise<PartnerRateAdjustResult> {
  return http.post<PartnerRateAdjustResult>('/v1/partner/rate/self-adjust', payload, {
    idempotencyKey
  })
}

// ------------------------------------------------------------------ §18.1 服务商侧补齐端点

export interface PartnerQualificationRow {
  readonly qual_no: string
  readonly mch_no: string
  readonly mch_name: string
  readonly qual_type: string
  readonly qual_name: string
  readonly cert_no: string
  readonly valid_to: string | null
  readonly status: string
  readonly version: number
}

/** GET /v1/partner/qualifications：只看自家商户（§6.12）。 */
export function fetchPartnerQualifications(params?: {
  mch_no?: string
  status?: string
}): Promise<PartnerQualificationRow[]> {
  return http.get<PartnerQualificationRow[]>('/v1/partner/qualifications', params)
}

export interface PartnerStaffRow {
  readonly user_no: string
  readonly login_name: string
  readonly real_name: string | null
  readonly mobile_mask: string | null
  readonly status: string
  readonly roles: readonly string[]
}

export interface PartnerRoleRow {
  readonly role_code: string
  readonly role_name: string
  readonly builtin: boolean
}

/** GET /v1/partner/staff：服务商子账号（§5.6.3，数据域只取令牌）。 */
export function fetchPartnerStaff(params?: {
  status?: string
  keyword?: string
  page?: number
  page_size?: number
}): Promise<{ list: PartnerStaffRow[]; total: number }> {
  return http.get('/v1/partner/staff', params)
}

/** GET /v1/partner/roles：平台白名单内的角色模板（不含平台专属码）。 */
export function fetchPartnerRoles(): Promise<PartnerRoleRow[]> {
  return http.get<PartnerRoleRow[]>('/v1/partner/roles')
}

export function createPartnerStaff(
  payload: { login_name: string; role_code: string },
  idempotencyKey: string
): Promise<PartnerStaffRow> {
  return http.post('/v1/partner/staff', payload, { idempotencyKey })
}

export function changePartnerStaffRole(
  payload: { user_no: string; role_code: string },
  idempotencyKey: string
): Promise<PartnerStaffRow> {
  return http.post('/v1/partner/staff/role', payload, { idempotencyKey })
}

export function changePartnerStaffStatus(
  payload: { user_no: string; status: string },
  idempotencyKey: string
): Promise<PartnerStaffRow> {
  return http.post('/v1/partner/staff/status', payload, { idempotencyKey })
}

export interface PartnerChannelAuthRow {
  readonly mchNo: string
  readonly channelCode: string
  readonly sourceNo: string
  readonly channelMerchantId: string | null
  readonly reportStatus: string
  readonly expireAt: string | null
}

/** GET /v1/partner/channel-auth：本服务商名下商户渠道授权状态（§4.13.3）。 */
export function fetchPartnerChannelAuth(): Promise<PartnerChannelAuthRow[]> {
  return http.get<PartnerChannelAuthRow[]>('/v1/partner/channel-auth')
}
