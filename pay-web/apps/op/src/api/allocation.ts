import { describeRequestError } from '@pos-web/shared'
import { http } from './instance'
import { fetchAdminSources, type SourceView } from './source'

/**
 * 号源分配管理（需求 §4.10.4，OP-A3 / P-OP-19）。
 *
 * 契约来源：`SourceAllocationAdminController.java` / `SourceAllocationVo.java`
 * / `SourceQuotaVo.java` / `SourceGrantRequest.java` / `SourceRevokeRequest.java`。
 * 运行时 JSON 为全局 SNAKE_CASE，因此本文件字段名与后端 record 一一对应。
 *
 * 口径：
 * - 分配是**授权关系**，不是字段拷贝；后端只有「分配关系」与「号源额度」两类数据；
 * - 可分配上限 = 总额度 ×（1 − 机动比例），机动池不可分配（后端向下取整）；
 * - 后端**没有** in_transit_fen / open_refund_count / alloc_no 字段：在途校验发生在
 *   服务端 revoke 时，失败原因通过错误 message（即 blocked_reason）返回，前端不伪造这些数；
 * - 后端**没有**对账（CONSISTENCY）端点，也没有批量额度端点。
 */

/** 后端 `SourceAllocationVo` 的运行时镜像（11 字段，全 snake_case）。 */
export interface AllocationRow {
  readonly source_no: string
  readonly mch_no: string
  readonly tenant_id: string
  /** null = 不限场景（后端用 isNull 查询，不能当成空串）。 */
  readonly scene: string | null
  readonly allocated_fen: number
  readonly used_fen: number
  /** ACTIVE / REVOKED（后端 PO 的真实枚举）。 */
  readonly status: string
  readonly granted_by: string | null
  readonly granted_at: string | null
  readonly revoked_at: string | null
  readonly revoke_reason: string | null
}

/** 后端 `SourceQuotaVo`。三个数都由服务端算，前端不得自行反推。 */
export interface AllocationQuota {
  readonly source_no: string
  readonly total_quota_fen: number
  readonly reserve_ratio_bp: number
  /** 可分配总额度（已扣除机动池）。 */
  readonly allocatable_fen: number
  /** 已分配合计（只统计 ACTIVE）。 */
  readonly allocated_fen: number
  /** remaining = max(0, allocatable − allocated)。 */
  readonly remaining_fen: number
}

/**
 * 号源视角聚合行：额度来自 `/allocation/quota`，展示元数据来自 `/source/list`。
 * `reserve_fen` 是唯一前端派生值 = total − allocatable（与后端向下取整口径一致）。
 */
export interface AllocationBySource {
  readonly source_no: string
  readonly source_name: string
  readonly channel_name: string | null
  readonly status: string
  readonly total_quota_fen: number
  readonly allocatable_fen: number
  readonly allocated_fen: number
  readonly remaining_fen: number
  readonly reserve_fen: number
  readonly reserve_ratio_bp: number
  /** 该号源下 ACTIVE 分配关系数（不是商户档案数）。 */
  readonly merchant_count: number
  /** 号源侧单商户硬顶；后端分配端点不下发，缺失时为 null，界面显示「未提供」。 */
  readonly single_limit_fen: number | null
  readonly daily_limit_fen: number | null
}

/** 按商户视角的一行：由后端 VO 按 tenant_id + mch_no 聚合，不新增后端字段。 */
export interface AllocationByMerchant {
  readonly key: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly source_count: number
  readonly allocated_total_fen: number
  readonly used_total_fen: number
  readonly sources: readonly {
    readonly source_no: string
    readonly scene: string | null
    readonly allocated_fen: number
    readonly used_fen: number
    readonly status: string
  }[]
}

/** `/source/list` 在真实后端只保证这些字段；额外展示字段按可选读取，缺就显示「—」。 */
type SourceMeta = SourceView & {
  readonly channel_name?: string
  readonly single_limit_fen?: number
  readonly daily_limit_fen?: number
}

/** 后端无「列出全部号源分配」端点：先取号源清单，再按号源并发取关系（无批量接口）。 */
function listSourceNos(): Promise<readonly SourceMeta[]> {
  return fetchAdminSources({}) as Promise<readonly SourceMeta[]>
}

/** GET `/v1/admin/source/allocations?source_no=…` —— 视角一：某号源下的全部分配。 */
export function fetchAllocationsBySource(sourceNo: string): Promise<AllocationRow[]> {
  return http.get<AllocationRow[]>('/v1/admin/source/allocations', { source_no: sourceNo })
}

/**
 * 分配明细行。
 *
 * 传 source_no 时走后端视角一；不传时并发遍历号源清单后合并
 * （后端没有全量列表端点，且不允许臆造固定 source_no）。
 */
export async function fetchAllocationRows(sourceNo?: string): Promise<AllocationRow[]> {
  if (sourceNo) return fetchAllocationsBySource(sourceNo)
  const sources = await listSourceNos()
  const groups = await Promise.all(
    sources.map((source) => fetchAllocationsBySource(source.source_no))
  )
  return groups.flat()
}

/**
 * GET `/v1/admin/source/allocations/by-merchant?tenant_id=…` —— 视角二。
 *
 * tenant_id 必填：由调用方从会话身份或用户指定的租户上下文传入，不写死任何值。
 * mch_no 为后端可选过滤参数。
 */
export function fetchAllocationsByMerchant(
  tenantId: string,
  mchNo?: string
): Promise<AllocationRow[]> {
  return http.get<AllocationRow[]>('/v1/admin/source/allocations/by-merchant', {
    tenant_id: tenantId,
    ...(mchNo ? { mch_no: mchNo } : {})
  })
}

/** GET `/v1/admin/source/allocation/quota?source_no=…` —— 后端 SourceQuotaVo。 */
export function fetchAllocationQuota(sourceNo: string): Promise<AllocationQuota> {
  return http.get<AllocationQuota>('/v1/admin/source/allocation/quota', {
    source_no: sourceNo
  })
}

/**
 * 号源视角聚合：一次取号源清单，再按号源并发取「额度 + 分配关系」。
 * `Promise.all` 保证任一请求失败即整页报错，避免把半个额度视图当成完整数据展示。
 */
export async function fetchAllocationSourceOverview(): Promise<{
  readonly sources: readonly AllocationBySource[]
  readonly rows: readonly AllocationRow[]
}> {
  const sources = await listSourceNos()
  const details = await Promise.all(
    sources.map(async (source) => {
      const [quota, rows] = await Promise.all([
        fetchAllocationQuota(source.source_no),
        fetchAllocationsBySource(source.source_no)
      ])
      const view: AllocationBySource = {
        source_no: source.source_no,
        source_name: source.source_name,
        channel_name: source.channel_name ?? null,
        status: source.status,
        total_quota_fen: quota.total_quota_fen,
        allocatable_fen: quota.allocatable_fen,
        allocated_fen: quota.allocated_fen,
        remaining_fen: quota.remaining_fen,
        reserve_fen: Math.max(0, quota.total_quota_fen - quota.allocatable_fen),
        reserve_ratio_bp: quota.reserve_ratio_bp,
        merchant_count: rows.filter((row) => row.status === 'ACTIVE').length,
        single_limit_fen: source.single_limit_fen ?? null,
        daily_limit_fen: source.daily_limit_fen ?? null
      }
      return { view, rows }
    })
  )
  return {
    sources: details.map((item) => item.view),
    rows: details.flatMap((item) => item.rows)
  }
}

/** 把后端 VO 按 tenant_id + mch_no 聚合为商户视角；不引入 mch_name 等后端没有的字段。 */
export function groupAllocationsByMerchant(
  rows: readonly AllocationRow[]
): AllocationByMerchant[] {
  const groups = new Map<string, AllocationByMerchant>()
  for (const row of rows) {
    const key = `${row.tenant_id}|${row.mch_no}`
    const existing = groups.get(key)
    const sourceItem = {
      source_no: row.source_no,
      scene: row.scene,
      allocated_fen: row.allocated_fen,
      used_fen: row.used_fen,
      status: row.status
    }
    if (existing) {
      groups.set(key, {
        ...existing,
        source_count: existing.source_count + 1,
        allocated_total_fen: existing.allocated_total_fen + row.allocated_fen,
        used_total_fen: existing.used_total_fen + row.used_fen,
        sources: [...existing.sources, sourceItem]
      })
      continue
    }
    groups.set(key, {
      key,
      tenant_id: row.tenant_id,
      mch_no: row.mch_no,
      source_count: 1,
      allocated_total_fen: row.allocated_fen,
      used_total_fen: row.used_fen,
      sources: [sourceItem]
    })
  }
  return [...groups.values()]
}

/**
 * 分配额度：POST `/v1/admin/source/allocation/grant`。
 *
 * 后端 `SourceGrantRequest` = `{source_no,mch_no,tenant_id,scene,requested_fen}`；
 * 返回 `SourceAllocationVo`。**不再**返回分配后的三个额度数——调用方必须在成功后
 * 二次调 `fetchAllocationQuota(source_no)` 取得最新「已分配 / 剩余可分配 / 机动池」。
 */
export interface AllocatePayload {
  readonly source_no: string
  readonly mch_no: string
  /** 商户所属租户，不是当前登录账号的租户；由操作人显式指定。 */
  readonly tenant_id: string
  /** null = 该号源不限场景。 */
  readonly scene: string | null
  readonly requested_fen: number
}

export type AllocateResult = AllocationRow

export function allocateQuota(
  payload: AllocatePayload,
  idempotencyKey: string
): Promise<AllocateResult> {
  return http.post<AllocateResult>('/v1/admin/source/allocation/grant', payload, {
    idempotencyKey
  })
}

/**
 * 回收额度：POST `/v1/admin/source/allocation/revoke`。
 *
 * 硬规则：**有在途不得回收**。后端在 `revoke` 内查 `TradeQueryApi.countInFlight`，
 * 拒绝时抛业务异常，其 message 就是 blocked_reason（含在途笔数与金额）。
 * 前端把原文展示，不改写为「操作失败」，也不伪造 `in_transit_fen`。
 */
export interface RecyclePayload {
  readonly source_no: string
  readonly mch_no: string
  readonly scene: string | null
  /** 审计必填：为什么收回这笔授权。 */
  readonly reason: string
}

export type RecycleResult = AllocationRow

export function recycleQuota(
  payload: RecyclePayload,
  idempotencyKey: string
): Promise<RecycleResult> {
  return http.post<RecycleResult>('/v1/admin/source/allocation/revoke', payload, {
    idempotencyKey
  })
}

/** 原样呈现服务端 blocked_reason（含 request_id），仅在无 message 时给兜底文案。 */
export function describeAllocationBlock(caught: unknown): string {
  return describeRequestError(caught, '回收被拒绝：服务端未返回原因')
}
