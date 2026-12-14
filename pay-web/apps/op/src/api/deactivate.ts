import type { PageResult } from '@pos-web/request'
import { http } from './instance'

/**
 * 停用作业链（需求 §5.5、§6.13.2，P-OP-26）。
 *
 * 六步固定顺序**不可调换**，四条理由（§5.5.1 原文）：
 * ① 入口不冻结，一边清在途一边进新单，永远清不干净；
 * ② 停用不以"在途为零"为前置，而以"在途已指派处置人"为前置；
 * ③ 兜底申报先于承接人固化，但审批人必须先行指定；
 * ④ 报备处置在最后——撤销不可逆。
 *
 * 另一个必须写进界面的反差：**停用后四项能力仍可用**（退款/对账/查询/结算）。
 * 停用 = 停止新增，不是冻结全部。写错这一句会让运营以为停用后钱就查不了了。
 */

export const DEACTIVATE_STEP_META: readonly {
  readonly code: string
  readonly no: number
  readonly label: string
  readonly detail: string
}[] = [
  {
    code: 'APPLY',
    no: 1,
    label: '提交申请',
    detail: '填写停用原因与生效范围；服务商侧只能提交申请，审批通过前主体状态不变'
  },
  {
    code: 'IMPACT_PREVIEW',
    no: 2,
    label: '影响面预览',
    detail: '列出名下商户、号源、应用、在途笔数与金额；这组数决定后面要给谁做承接'
  },
  {
    code: 'IN_TRANSIT_CONFIRM',
    no: 3,
    label: '在途逐笔确认',
    detail: '支付中/退款中/分账中/争议中逐笔列出并逐笔确认处置人，不允许整体勾选'
  },
  {
    code: 'HANDOVER',
    no: 4,
    label: '义务承接人指定',
    detail: '退款、对账、结算、分润四项各有承接岗位；缺任一项不得进入下一步'
  },
  {
    code: 'PLATFORM_APPROVE',
    no: 5,
    label: '平台审批',
    detail: '审批通过才改状态；审批中主体状态、交易能力都不变'
  },
  {
    code: 'EXECUTED',
    no: 6,
    label: '执行停用',
    detail: '入口冻结、租户侧只读；退款/对账/查询/结算四项能力仍可用，由承接人继续'
  }
]

/** 停用后仍然可用的四项能力（§5.5.7 只读分层：平台履约写白名单）。 */
export const PRESERVED_ABILITIES: readonly {
  readonly key: string
  readonly label: string
  readonly detail: string
}[] = [
  { key: 'REFUND', label: '退款', detail: '既有单据的退款受理、查单、重试仍可执行' },
  { key: 'RECON', label: '对账', detail: '拉单、比对、差异处置、调账（双人）仍可执行' },
  { key: 'QUERY', label: '查询', detail: '只读查询按角色裁剪，存续期内仍可导出' },
  { key: 'SETTLE', label: '结算', detail: '结算单生成、复核、划付、分润记账与发放仍可执行' }
]

export interface DeactivateOrder {
  readonly order_no: string
  readonly subject_type: string
  readonly subject_no: string
  readonly subject_name: string
  readonly tenant_id: string
  readonly applicant: string
  readonly current_step: number
  readonly step_code: string
  readonly reason: string
  readonly status: string
  readonly in_transit_count: number
  readonly in_transit_amount_fen: number
  readonly in_transit_amount_display: string
  readonly created_at: string
  readonly approved_by: string | null
}

export interface DeactivateStepView {
  readonly step_no: number
  readonly step_code: string
  readonly done: boolean
  readonly current: boolean
}

export interface InTransitItem {
  readonly item_no: string
  readonly pay_no: string
  readonly mch_no: string
  readonly amount_fen: number
  readonly amount_display: string
  readonly status: string
  readonly created_at: string
  readonly confirmed: boolean
}

export interface DeactivateDetail extends DeactivateOrder {
  readonly steps: readonly DeactivateStepView[]
  readonly preserved: readonly { readonly key: string; readonly label: string }[]
}

export interface DeactivateQuery {
  readonly status?: string
  readonly subject_type?: string
  readonly keyword?: string
  readonly page?: number
  readonly page_size?: number
}

export function fetchDeactivateOrders(query: DeactivateQuery): Promise<PageResult<DeactivateOrder>> {
  return http.getPage<DeactivateOrder>('/v1/admin/deactivate/orders', { ...query })
}

export function fetchDeactivateDetail(orderNo: string): Promise<DeactivateDetail> {
  return http.get<DeactivateDetail>('/v1/admin/deactivate/orders/detail', { order_no: orderNo })
}

export function fetchInTransitItems(orderNo: string): Promise<InTransitItem[]> {
  return http.get<InTransitItem[]>('/v1/admin/deactivate/orders/items', { order_no: orderNo })
}

export function advanceDeactivate(
  payload: { readonly order_no: string; readonly target_step: string; readonly note: string },
  idempotencyKey: string
): Promise<{ readonly order_no: string; readonly step_code: string; readonly status: string }> {
  return http.post('/v1/admin/deactivate/orders/advance', payload, { idempotencyKey })
}

export function approveDeactivate(
  payload: { readonly order_no: string; readonly decision: 'APPROVE' | 'REJECT'; readonly comment: string },
  idempotencyKey: string
): Promise<{ readonly order_no: string; readonly status: string; readonly approved_by: string }> {
  return http.post('/v1/admin/deactivate/orders/approve', payload, { idempotencyKey })
}

export const DEACTIVATE_STATUS_LABEL: Readonly<Record<string, string>> = {
  PENDING: '作业中',
  EXECUTED: '已停用',
  REJECTED: '已驳回',
  WITHDRAWN: '已撤回'
}

/**
 * 能否执行停用（纯函数）。
 *
 * 三个闸门顺序不可调换，与 §5.5.1 的四条理由一一对应：
 * 先看在途是否逐笔确认（否则清不干净），再看承接人是否指定（否则义务无人履行），
 * 最后看是否到了审批步（审批通过才改状态）。
 */
export interface ExecuteGate {
  readonly key: string
  readonly label: string
  readonly passed: boolean
  readonly detail: string
}

export function evaluateExecuteGates(input: {
  readonly currentStep: number
  readonly inTransitItems: readonly InTransitItem[]
  readonly handoverDone: boolean
}): readonly ExecuteGate[] {
  const unconfirmed = input.inTransitItems.filter((item) => !item.confirmed)
  return [
    {
      key: 'in_transit',
      label: '在途已逐笔确认',
      passed: unconfirmed.length === 0,
      detail:
        input.inTransitItems.length === 0
          ? '当前没有在途单据'
          : unconfirmed.length === 0
            ? `${input.inTransitItems.length} 笔在途已逐笔确认处置人`
            : `仍有 ${unconfirmed.length} 笔在途未确认：${unconfirmed
                .map((item) => item.pay_no)
                .join('、')}。停用不以清零为前置，但必须每笔有归属人`
    },
    {
      key: 'handover',
      label: '义务承接人已指定',
      passed: input.handoverDone,
      detail: input.handoverDone
        ? '退款、对账、结算、分润四项已各有承接岗位'
        : '退款、对账、结算、分润四项必须逐一指定承接岗位，缺任一项不得进入审批'
    },
    {
      key: 'step',
      label: '已到平台审批步',
      passed: input.currentStep >= 5,
      detail:
        input.currentStep >= 5
          ? '当前处于第 5 步（平台审批），可以提交审批结论'
          : `当前处于第 ${input.currentStep} 步，六步链不可跳步；请先完成前序步骤`
    }
  ]
}

/* ------------------------------------------------------------ §6.13.2 申请闭环 */

export interface DeactivatePreviewRow {
  readonly mch_no: string
  readonly mch_name: string
  readonly tenant_id: string
  readonly inflight_count: number
  readonly inflight_amount_fen: number
  readonly unsettled_refund_fen: number
  readonly unsettled_split_fen: number
  readonly open_dispute: number
  readonly pending_apply_no: string | null
}

/** 平台侧影响面预览（批量停用必须二次确认 + 影响面预览）。 */
export function previewAdminDeactivate(
  payload: { mch_nos: readonly string[] } | { tenant_id?: string; mch_no: string }
): Promise<DeactivatePreviewRow[]> {
  return http.post<DeactivatePreviewRow[]>('/v1/admin/mch/deactivate-preview', payload)
}

/** 服务商侧影响面预览：只返回自己名下商户。 */
export function previewPartnerDeactivate(payload: {
  mch_nos: readonly string[]
}): Promise<DeactivatePreviewRow[]> {
  return http.post<DeactivatePreviewRow[]>('/v1/partner/merchants/deactivate-preview', payload)
}

export interface DeactivateApplyPayload {
  readonly tenant_id?: string
  readonly mch_no: string
  readonly apply_type?: 'SUSPEND' | 'RESTORE'
  readonly reason_code: string
  readonly reason: string
  readonly attachments: string
  readonly planned_effective_at: string
  readonly notify_method: string
  readonly impact_confirmed: boolean
  readonly inflight_confirmed?: boolean
  readonly approval_no?: string
}

export interface DeactivateApplyResult {
  readonly op_no: string
  readonly status: string
  readonly reused: boolean
}

/** 服务商发起停用申请：只建申请单，审批通过前商户状态不变。 */
export function applyPartnerDeactivate(
  payload: DeactivateApplyPayload,
  idempotencyKey: string
): Promise<DeactivateApplyResult> {
  return http.post<DeactivateApplyResult>('/v1/partner/merchants/deactivate-apply', payload, {
    idempotencyKey
  })
}

/** 服务商撤回（审批通过前）：通过后只能走恢复申请。 */
export function withdrawPartnerDeactivate(
  payload: { op_no: string; reason?: string },
  idempotencyKey: string
): Promise<DeactivateApplyResult> {
  return http.post<DeactivateApplyResult>('/v1/partner/merchants/deactivate-withdraw', payload, {
    idempotencyKey
  })
}

/** 服务商发起恢复申请（商户已停用时）。 */
export function applyPartnerRestore(
  payload: DeactivateApplyPayload,
  idempotencyKey: string
): Promise<DeactivateApplyResult> {
  return http.post<DeactivateApplyResult>('/v1/partner/merchants/restore-apply', payload, {
    idempotencyKey
  })
}

/** 平台复核恢复申请：通过后商户状态回 ACTIVE。 */
export function approveRestore(
  payload: { op_no: string; approved: boolean; remark?: string },
  idempotencyKey: string
): Promise<DeactivateApplyResult> {
  return http.post<DeactivateApplyResult>('/v1/admin/mch/restore/approve', payload, {
    idempotencyKey
  })
}
