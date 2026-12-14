import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import * as allocationApi from '../allocation'
import {
  allocate,
  allocationQuota,
  allocationsBySource,
  checkAllocate,
  merchantCapOf,
  recycle
} from './allocation'

/**
 * 分配额度校验与后端契约（需求 §4.10.4 + §3.6）。
 *
 * fixtures 扮演后端：载荷、响应字段必须与 `SourceAllocationVo` / `SourceQuotaVo`
 * 一致，否则页面在 fixtures 下能跑、接真后端却必失败。
 *
 * 校验与落库分离（`checkAllocate` 不改状态），因此可以安全反复调用。
 */
describe('分配额度校验', () => {
  const pick = (no: string) => {
    const row = allocationsBySource().find((item) => item.source_no === no)
    if (!row) throw new Error(`缺号源 ${no}`)
    return row
  }

  it('可分配由服务端口径给出，机动池不参与', () => {
    const row = pick('B-001')
    expect(row.allocated_fen).toBe(0)
    expect(row.remaining_fen).toBe(row.allocatable_fen)
    expect(row.reserve_fen).toBe(row.total_quota_fen - row.allocatable_fen)
  })

  it('超额分配被拒，并同时给出「已分配 / 可分配 / 本次申请」三个数', () => {
    const row = pick('A-001')
    expect(row.status).toBe('EFFECTIVE')
    expect(row.remaining_fen).toBeGreaterThan(0)

    const check = checkAllocate({
      source_no: 'A-001',
      mch_no: 'M202600004',
      quota_fen: row.remaining_fen + 1
    })
    expect(check.ok).toBe(false)
    if (check.ok) return
    expect(check.reason).toContain('超额分配')
    expect(check.reason).toContain('已分配')
    expect(check.reason).toContain('可分配')
    expect(check.reason).toContain('本次申请')
    expect(check.reason).toContain('不可分配')
  })

  it('单商户额度不得超过号源限额（取单笔与日限额的较小者）', () => {
    const row = pick('A-002')
    const cap = merchantCapOf(row)
    expect(cap).toBe(Math.min(row.single_limit_fen ?? 0, row.daily_limit_fen ?? 0))
    expect(row.remaining_fen).toBeGreaterThan(cap)

    const check = checkAllocate({
      source_no: 'A-002',
      mch_no: 'M202600004',
      quota_fen: cap + 1
    })
    expect(check.ok).toBe(false)
    if (check.ok) return
    expect(check.reason).toContain('单商户额度超限')
    expect(check.reason).toContain('单笔限额与日限额的较小者')
  })

  it('同一商户追加分配按累计判断，不是只看本次', () => {
    const row = pick('A-001')
    const cap = merchantCapOf(row)
    const check = checkAllocate({
      source_no: 'A-001',
      mch_no: 'M202600001',
      quota_fen: cap
    })
    expect(check.ok).toBe(false)
    if (check.ok) return
    expect(check.reason.length).toBeGreaterThan(10)
  })

  it('额度必须是大于 0 的整数分', () => {
    for (const bad of [0, -1, 1.5]) {
      const check = checkAllocate({ source_no: 'A-001', mch_no: 'M202600004', quota_fen: bad })
      expect(check.ok).toBe(false)
      if (check.ok) continue
      expect(check.reason).toContain('整数分')
    }
  })

  it('号源不存在、已下线、已停用、未生效都拒绝', () => {
    expect(checkAllocate({ source_no: 'NOT-EXIST', mch_no: 'M1', quota_fen: 100 }).ok).toBe(false)

    const cases: readonly [string, string][] = [
      ['E-001', '已下线'],
      ['C-001', '已停用'],
      ['B-001', '未生效']
    ]
    for (const [sourceNo, label] of cases) {
      const check = checkAllocate({ source_no: sourceNo, mch_no: 'M202600004', quota_fen: 100 })
      expect(check.ok, `${sourceNo} 应被拒`).toBe(false)
      if (!check.ok) expect(check.reason).toContain(label)
    }
  })

  it('合法额度通过校验，且落库后已分配合计增加、可分配减少', () => {
    const before = pick('A-001')
    const amount = 400000 // 4,000 元，低于单商户上限 5,000 元、低于可分配 72,000 元
    expect(amount).toBeLessThanOrEqual(merchantCapOf(before))
    expect(amount).toBeLessThanOrEqual(before.remaining_fen)

    expect(checkAllocate({ source_no: 'A-001', mch_no: 'M202600004', quota_fen: amount }).ok).toBe(
      true
    )
    allocate({
      source_no: 'A-001',
      mch_no: 'M202600004',
      tenant_id: 't203',
      scene: '被扫',
      requested_fen: amount
    })

    const after = pick('A-001')
    expect(after.allocated_fen).toBe(before.allocated_fen + amount)
    expect(after.remaining_fen).toBe(before.remaining_fen - amount)
  })
})

describe('grant / revoke / quota 后端契约', () => {
  /** 后端 SourceAllocationVo 的 11 个字段，一个不能多一个不能少。 */
  const VO_KEYS = [
    'source_no',
    'mch_no',
    'tenant_id',
    'scene',
    'allocated_fen',
    'used_fen',
    'status',
    'granted_by',
    'granted_at',
    'revoked_at',
    'revoke_reason'
  ].sort()

  it('grant 返回 SourceAllocationVo；回读 quota 后三个数同步更新', () => {
    const before = allocationQuota('A-Z001')
    const payload = {
      source_no: 'A-Z001',
      mch_no: 'M202600004',
      tenant_id: 't203',
      scene: '被扫',
      requested_fen: 100000
    }
    expect(checkAllocate({ source_no: payload.source_no, mch_no: payload.mch_no, quota_fen: payload.requested_fen }).ok).toBe(
      true
    )

    const granted = allocate(payload)
    expect(Object.keys(granted).sort()).toEqual(VO_KEYS)
    expect(granted.tenant_id).toBe('t203')
    expect(granted.scene).toBe('被扫')
    expect(granted.status).toBe('ACTIVE')

    // 页面展示的三个数来自 grant 后的二次 quota 回读，而不是 grant 响应体。
    const after = allocationQuota('A-Z001')
    expect(after.allocated_fen).toBe(before.allocated_fen + payload.requested_fen)
    expect(after.remaining_fen).toBe(before.remaining_fen - payload.requested_fen)
    expect(after.total_quota_fen - after.allocatable_fen).toBe(
      before.total_quota_fen - before.allocatable_fen
    )

    // 成功后立刻回收，恢复基线，避免测试顺序影响其它用例。
    const revoked = recycle({
      source_no: payload.source_no,
      mch_no: payload.mch_no,
      scene: payload.scene,
      reason: '测试回收'
    })
    expect(revoked.ok).toBe(true)
    expect(allocationQuota('A-Z001').allocated_fen).toBe(before.allocated_fen)
  })

  it('revoke 必填 reason：空原因拒绝且不改动状态', () => {
    const before = allocationQuota('A-Z001').allocated_fen
    const result = recycle({
      source_no: 'A-Z001',
      mch_no: 'M202600004',
      scene: '被扫',
      reason: '   '
    })
    expect(result.ok).toBe(false)
    if (result.ok) return
    expect(result.blocked_reason).toContain('回收原因必填')
    expect(allocationQuota('A-Z001').allocated_fen).toBe(before)
  })

  it('有在途拒绝回收，blocked_reason 带笔数与金额（不伪造 VO 字段）', () => {
    const result = recycle({
      source_no: 'A-002',
      mch_no: 'M202600002',
      scene: '被扫',
      reason: '商户停用'
    })
    expect(result.ok).toBe(false)
    if (result.ok) return
    expect(result.blocked_reason).toContain('在途 1 笔')
    expect(result.blocked_reason).toContain('6800')
    expect(result.in_transit_count).toBe(1)
    // 后端 VO 没有 in_transit_fen：拒绝原因只走错误通道，不进 VO。
    expect(Object.keys(result)).not.toContain('in_transit_fen')
  })

  it('CONSISTENCY 不再存在：api 无导出、视图无页签、端点不是旧 view 路径', () => {
    expect('fetchAllocationConsistency' in allocationApi).toBe(false)
    expect('AllocationConsistency' in allocationApi).toBe(false)

    const apiSource = readFileSync(resolve(process.cwd(), 'src/api/allocation.ts'), 'utf8')
    expect(apiSource).not.toMatch(/view\s*:\s*'CONSISTENCY'/)
    expect(apiSource).not.toMatch(/\/v1\/admin\/source\/allocation['"`]/)
    expect(apiSource).toContain('/v1/admin/source/allocations')
    expect(apiSource).toContain('/v1/admin/source/allocations/by-merchant')
    expect(apiSource).toContain('/v1/admin/source/allocation/grant')
    expect(apiSource).toContain('/v1/admin/source/allocation/revoke')
    expect(apiSource).toContain('/v1/admin/source/allocation/quota')

    const viewSource = readFileSync(
      resolve(process.cwd(), 'src/views/channel/AllocationView.vue'),
      'utf8'
    )
    expect(viewSource).not.toContain('fetchAllocationConsistency')
    expect(viewSource).not.toContain(':consistency=')
  })
})
