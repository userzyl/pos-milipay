import { formatFen } from '@pos-web/shared'
import { formatBp as formatBpOf } from '../rate-rules'
import {
  groupAllocationsByMerchant,
  type AllocationByMerchant,
  type AllocationBySource,
  type AllocationQuota,
  type AllocationRow
} from '../allocation'
import { FIXTURE_NOW, MERCHANTS, SOURCES } from './seed'

/**
 * 号源分配 fixtures —— 数据形状严格按后端 `SourceAllocationVo` / `SourceQuotaVo`。
 *
 * 真实契约没有 alloc_no / in_transit_fen / open_refund_count / mch_name：
 * 在途校验由后端 `revoke` 内部完成，失败时把 blocked_reason 放在错误 message 里。
 * 本文件用一个**模块内私有**的在途样本演示拒绝路径，该样本不会出现在任何 VO 响应里。
 *
 * 所有写操作都改同一份可变数组 `ALLOCATION_ROWS`：否则「分配成功但刷新回到原样」
 * 会在 fixtures 模式下重演（这正是旧实现被替换的原因）。
 */

/** 号源级机动比例（bp），1000 = 10%。与种子中的 reserve_ratio_bp 一致。 */
const RESERVE_RATIO: Readonly<Record<string, number>> = Object.fromEntries(
  SOURCES.map((source) => [source.source_no, source.reserve_ratio_bp])
)

/** 在途样本：键 = source_no|mch_no，值 = {笔数, 金额(分)}。不进入任何 VO 响应。 */
const IN_FLIGHT: ReadonlyMap<string, { readonly count: number; readonly fen: number }> = new Map([
  ['A-002|M202600002', { count: 1, fen: 6800 }]
])

function inFlightKey(sourceNo: string, mchNo: string): string {
  return `${sourceNo}|${mchNo}`
}

/** 号源总池（分）。沿用种子口径：source.allocated_fen 即渠道下发的总池。 */
function totalQuotaOf(sourceNo: string): number {
  return SOURCES.find((source) => source.source_no === sourceNo)?.allocated_fen ?? 0
}

/** 已分配 = 当前所有 ACTIVE 分配关系的 allocated_fen 之和（与后端 sumActiveAllocatedFen 同口径）。 */
export function allocatedOf(sourceNo: string): number {
  return ALLOCATION_ROWS.filter(
    (row) => row.source_no === sourceNo && row.status === 'ACTIVE'
  ).reduce((sum, row) => sum + row.allocated_fen, 0)
}

/** 后端 `SourceQuotaVo`，可分配额向下取整（与 SourceAllocationRules 一致）。 */
export function allocationQuota(sourceNo: string): AllocationQuota {
  const total = totalQuotaOf(sourceNo)
  const ratioBp = RESERVE_RATIO[sourceNo] ?? 1000
  const allocatable = total > 0 ? Math.floor((total * (10000 - ratioBp)) / 10000) : 0
  const allocated = allocatedOf(sourceNo)
  return {
    source_no: sourceNo,
    total_quota_fen: total,
    reserve_ratio_bp: ratioBp,
    allocatable_fen: allocatable,
    allocated_fen: allocated,
    remaining_fen: Math.max(0, allocatable - allocated)
  }
}

function tenantIdOf(mchNo: string): string {
  return MERCHANTS.find((mch) => mch.mch_no === mchNo)?.tenant_id ?? ''
}

function seedRow(
  sourceNo: string,
  mchNo: string,
  allocatedFen: number,
  usedFen: number,
  grantedAt: string,
  grantedBy: string
): AllocationRow {
  return {
    source_no: sourceNo,
    mch_no: mchNo,
    tenant_id: tenantIdOf(mchNo),
    scene: '被扫',
    allocated_fen: allocatedFen,
    used_fen: usedFen,
    status: 'ACTIVE',
    granted_by: grantedBy,
    granted_at: grantedAt,
    revoked_at: null,
    revoke_reason: null
  }
}

/**
 * 后端 `GET /v1/admin/source/allocations` 的响应体（可变）。
 *
 * 种子刻意让 A-002 有在途样本、F-001 已用接近分配额，便于验收「有在途拒绝回收」。
 */
export const ALLOCATION_ROWS: AllocationRow[] = [
  seedRow('A-001', 'M202600001', 12000000, 9600000, FIXTURE_NOW.toISOString(), 'admin'),
  seedRow('A-002', 'M202600002', 9600000, 2400000, FIXTURE_NOW.toISOString(), 'admin'),
  seedRow('A-Z001', 'M202600003', 7200000, 1800000, FIXTURE_NOW.toISOString(), 'ops.wang'),
  seedRow('F-001', 'M202600004', 40000000, 3200000, FIXTURE_NOW.toISOString(), 'ops.wang')
]

/**
 * 号源视角汇总（兼容旧导出名）。字段改为 `total_quota_fen / allocatable_fen / remaining_fen`
 * 等后端额度口径，不再携带后端没有的 quota_display / single_limit_display 等臆造字段。
 */
export function allocationsBySource(): readonly AllocationBySource[] {
  return SOURCES.map((source) => {
    const quota = allocationQuota(source.source_no)
    return {
      source_no: source.source_no,
      source_name: source.source_name,
      channel_name: source.channel_name,
      status: source.status,
      total_quota_fen: quota.total_quota_fen,
      allocatable_fen: quota.allocatable_fen,
      allocated_fen: quota.allocated_fen,
      remaining_fen: quota.remaining_fen,
      reserve_fen: Math.max(0, quota.total_quota_fen - quota.allocatable_fen),
      reserve_ratio_bp: quota.reserve_ratio_bp,
      merchant_count: ALLOCATION_ROWS.filter(
        (row) => row.source_no === source.source_no && row.status === 'ACTIVE'
      ).length,
      single_limit_fen: source.single_limit_fen,
      daily_limit_fen: source.daily_limit_fen
    }
  })
}

/** 按商户视角：从 VO 聚合（兼容旧导出名）。 */
export const ALLOCATIONS_BY_MERCHANT: readonly AllocationByMerchant[] =
  groupAllocationsByMerchant(ALLOCATION_ROWS)

/**
 * @deprecated 后端无对账端点，`fetchAllocationConsistency` 已删除。
 * 此常量仅为兼容尚未切换的旧 routes.ts import；主理人删除旧路由后可直接移除。
 */
export const ALLOCATION_CONSISTENCY: null = null

/** 单商户上限：取单笔与日限额的较小者（§3.6）。 */
export function merchantCapOf(source: AllocationBySource): number {
  return Math.min(source.single_limit_fen ?? 0, source.daily_limit_fen ?? 0)
}

/** 某商户在某号源已占用的额度合计（追加分配要累加判断）。 */
function merchantUsedOnSource(sourceNo: string, mchNo: string): number {
  return ALLOCATION_ROWS.filter(
    (row) =>
      row.source_no === sourceNo && row.mch_no === mchNo && row.status === 'ACTIVE'
  ).reduce((sum, row) => sum + row.allocated_fen, 0)
}

/** 与 `grant()` 分离的校验：失败不改任何状态。 */
export function checkAllocate(payload: {
  source_no: string
  mch_no: string
  quota_fen: number
}): { ok: true } | { ok: false; reason: string } {
  const source = allocationsBySource().find((row) => row.source_no === payload.source_no)
  if (!source) return { ok: false, reason: '号源不存在' }
  // EFFECTIVE / WARNING 才能承接新分配；其余状态先被状态闸挡住。
  if (source.status !== 'EFFECTIVE' && source.status !== 'WARNING') {
    const label =
      source.status === 'OFFLINE'
        ? '已下线'
        : source.status === 'SUSPENDED'
          ? '已停用'
          : source.status === 'NOT_EFFECTIVE'
            ? '未生效'
            : source.status
    return { ok: false, reason: `号源当前状态为「${label}」，不能承接新的额度分配` }
  }
  const fen = Number(payload.quota_fen)
  if (!Number.isSafeInteger(fen) || fen <= 0) {
    return { ok: false, reason: '额度必须是大于 0 的整数分' }
  }

  const quota = allocationQuota(payload.source_no)
  // ① 号源剩余：三个数一起给，运营才能判断"差多少"。
  if (fen > quota.remaining_fen) {
    return {
      ok: false,
      reason:
        `超额分配：已分配 ${formatFen(quota.allocated_fen)}，` +
        `可分配 ${formatFen(quota.remaining_fen)}，本次申请 ${formatFen(fen)}。` +
        `机动池 ${formatFen(quota.total_quota_fen - quota.allocatable_fen)}` +
        `（${formatBpOf(quota.reserve_ratio_bp)}）不可分配。`
    }
  }

  // ② 单商户累计上限（后端 grant 不校验这一条，fixtures 保留为演示口径）。
  const cap = merchantCapOf(source)
  const usedByMerchant = merchantUsedOnSource(payload.source_no, payload.mch_no)
  if (usedByMerchant + fen > cap) {
    return {
      ok: false,
      reason:
        `单商户额度超限：该商户在 ${payload.source_no} 已占 ${formatFen(usedByMerchant)}，` +
        `本次申请 ${formatFen(fen)}，合计将达 ${formatFen(usedByMerchant + fen)}，` +
        `超过单商户上限 ${formatFen(cap)}（取单笔限额与日限额的较小者）。`
    }
  }
  return { ok: true }
}

/** 后端 `SourceGrantRequest` 的 fixture 载荷；附带旧键仅为兼容尚未切换的旧 routes.ts。 */
export interface GrantFixturePayload {
  readonly source_no: string
  readonly mch_no: string
  readonly tenant_id?: string
  readonly scene?: string | null
  readonly requested_fen?: number
  /** @deprecated 旧键，新路由不得使用。 */
  readonly quota_fen?: number
  /** @deprecated 旧键，新路由不得使用。 */
  readonly scene_scope?: string
}

/**
 * 授予额度：返回后端 `SourceAllocationVo` 口径的行。
 * 同号源 + 商户 + 场景 + 租户再次授予时按后端语义**追加**，不插第二条。
 */
export function allocate(payload: GrantFixturePayload): AllocationRow {
  const fen = Number(payload.requested_fen ?? payload.quota_fen ?? 0)
  const scene = payload.scene ?? payload.scene_scope ?? null
  const tenantId = payload.tenant_id || tenantIdOf(payload.mch_no)
  if (!Number.isSafeInteger(fen) || fen <= 0) {
    throw new Error('本次申请额度必须是大于 0 的整数分')
  }
  if (!tenantId) throw new Error('租户号必填')

  const existing = ALLOCATION_ROWS.find(
    (row) =>
      row.source_no === payload.source_no &&
      row.mch_no === payload.mch_no &&
      row.tenant_id === tenantId &&
      row.status === 'ACTIVE' &&
      row.scene === scene
  )
  if (existing) {
    const updated: AllocationRow = { ...existing, allocated_fen: existing.allocated_fen + fen }
    ALLOCATION_ROWS[ALLOCATION_ROWS.indexOf(existing)] = updated
    return updated
  }

  const created: AllocationRow = {
    source_no: payload.source_no,
    mch_no: payload.mch_no,
    tenant_id: tenantId,
    scene,
    allocated_fen: fen,
    used_fen: 0,
    status: 'ACTIVE',
    granted_by: 'admin',
    granted_at: FIXTURE_NOW.toISOString(),
    revoked_at: null,
    revoke_reason: null
  }
  ALLOCATION_ROWS.push(created)
  return created
}

/** 后端 `SourceRevokeRequest` 的 fixture 载荷；string 仅兼容旧 routes.ts 的 alloc_no 调用。 */
export interface RevokeFixturePayload {
  readonly source_no: string
  readonly mch_no: string
  readonly scene?: string | null
  readonly reason?: string
}

export type RevokeFixtureResult =
  | { readonly ok: true; readonly data: AllocationRow }
  | {
      readonly ok: false
      readonly blocked_reason: string
      readonly in_transit_count?: number
      readonly in_transit_amount_fen?: number
    }

/**
 * 回收额度：**有在途拒绝**，并把笔数与金额原样放进 blocked_reason。
 * reason 为审计必填（后端 Java 未做非空校验，fixtures 先按需求拦住）。
 */
export function recycle(input: string | RevokeFixturePayload): RevokeFixtureResult {
  if (typeof input === 'string') {
    return {
      ok: false,
      blocked_reason: '旧的 alloc_no 回收键已废弃：请按 source_no + mch_no + scene + reason 回收'
    }
  }
  if (!input.source_no || !input.mch_no) {
    return { ok: false, blocked_reason: '号源与商户必填' }
  }
  if (!input.reason || input.reason.trim() === '') {
    return { ok: false, blocked_reason: '回收原因必填（审计要求）' }
  }
  const found = ALLOCATION_ROWS.find(
    (row) =>
      row.source_no === input.source_no &&
      row.mch_no === input.mch_no &&
      row.status === 'ACTIVE' &&
      (input.scene === null || input.scene === undefined || input.scene === '' || row.scene === input.scene)
  )
  if (!found) return { ok: false, blocked_reason: '未找到生效中的分配关系' }

  const inFlight = IN_FLIGHT.get(inFlightKey(found.source_no, found.mch_no))
  if (inFlight && inFlight.count > 0) {
    return {
      ok: false,
      blocked_reason:
        `存在在途交易，拒绝回收额度：在途 ${inFlight.count} 笔，金额 ${inFlight.fen} 分` +
        '（§4.10.4 第 1091 行）',
      in_transit_count: inFlight.count,
      in_transit_amount_fen: inFlight.fen
    }
  }

  const revoked: AllocationRow = {
    ...found,
    status: 'REVOKED',
    revoked_at: FIXTURE_NOW.toISOString(),
    revoke_reason: input.reason.trim()
  }
  ALLOCATION_ROWS[ALLOCATION_ROWS.indexOf(found)] = revoked
  return { ok: true, data: revoked }
}
