import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  DIRECT_OWNER_SENTINEL,
  DM_SUSPEND_REASON_CODE,
  NO_DELETE_NOTE,
  checkOwnerSentinel,
  cancelDirect,
  checkCloseEligibility,
  combineGaps,
  combineReady,
  deactivateBlockers,
  deactivateDirect,
  editPolicy,
  updateDirectCommon
} from '@/api/dm-admin'
import { http } from './instance'

vi.mock('./instance', () => ({ http: { post: vi.fn(), get: vi.fn() } }))

/**
 * 直连商户三条硬规则的纯函数闸门（需求 §7.1.1 / §7.1.3 / §7.1.4）。
 *
 * 这些函数是**前后端共用口径**：页面用它决定界面呈现，fixtures（扮演后端）用它拒绝。
 * 口径若不一致，就会出现"界面绿、后端红"的假验收，因此在这里钉住。
 */
describe('归属标识哨兵值', () => {
  it('0 是唯一合法值', () => {
    expect(DIRECT_OWNER_SENTINEL).toBe(0)
    expect(checkOwnerSentinel(0).ok).toBe(true)
  })

  it('空值与非 0 一律拒绝', () => {
    expect(checkOwnerSentinel(null).ok).toBe(false)
    expect(checkOwnerSentinel(undefined).ok).toBe(false)
    expect(checkOwnerSentinel(1).ok).toBe(false)
    expect(checkOwnerSentinel('0').ok).toBe(true)
    // 空串必须视作"没填"：`Number('') === 0`，只做数值比较会把它误判成合法哨兵值。
    expect(checkOwnerSentinel('').ok).toBe(false)
    expect(checkOwnerSentinel('  ').ok).toBe(false)
    expect(checkOwnerSentinel('1').reason).toContain('当前为')
  })
})

describe('编辑边界（§7.1.3）', () => {
  it('通用字段直接改，其余四类需审批', () => {
    expect(editPolicy('common').directEdit).toBe(true)
    expect(editPolicy('common').requiresApproval).toBe(false)
    for (const field of ['subject', 'settle_account', 'channel_sign', 'rate'] as const) {
      expect(editPolicy(field).directEdit).toBe(false)
      expect(editPolicy(field).requiresApproval).toBe(true)
    }
  })

  it('主体信息明确"直连商户不得自助改"', () => {
    expect(editPolicy('subject').note).toContain('直连商户自助改会被拒')
  })

  it('渠道签约商户号"换号=重新签约"，不允许原地改', () => {
    expect(editPolicy('channel_sign').note).toContain('重新签约')
    expect(editPolicy('channel_sign').note).toContain('不允许原地改')
  })

  it('结算账户变更 T+1 生效，当日划付仍用旧账户', () => {
    const note = editPolicy('settle_account').note
    expect(note).toContain('T+1')
    expect(note).toContain('仍用旧账户')
  })
})

describe('合单四前置', () => {
  it('四项全满足才允许开启', () => {
    expect(
      combineReady({
        protocol_signed: true,
        channel_supports: true,
        risk_clear: true,
        settle_configured: true
      })
    ).toBe(true)
  })

  it('缺任一项即不通过，并逐条列出缺口', () => {
    const gaps = combineGaps({
      protocol_signed: false,
      channel_supports: true,
      risk_clear: false,
      settle_configured: false
    })
    expect(gaps).toEqual(['渠道协议未签', '风控有限制新增', '独立结算未配置'])
  })
})

describe('停用阻断项（§7.1.4）', () => {
  it('无阻断时返回空数组', () => {
    expect(
      deactivateBlockers({
        combine_enabled: false,
        in_transit_combine_count: 0,
        open_refund_count: 0
      })
    ).toEqual([])
  })

  it('合单未关 / 在途合单 / 未结退款 三项都会阻断，且带笔数', () => {
    const blockers = deactivateBlockers({
      combine_enabled: true,
      in_transit_combine_count: 3,
      open_refund_count: 1
    })
    expect(blockers).toHaveLength(3)
    expect(blockers[0]).toContain('合单能力仍开启')
    expect(blockers[1]).toContain('3 笔')
    expect(blockers[2]).toContain('1 笔')
  })
})

describe('删除入口', () => {
  it('说明文案必须给"为什么没有删除"', () => {
    expect(NO_DELETE_NOTE).toContain('不提供删除入口')
    expect(NO_DELETE_NOTE).toContain('可追溯性')
  })
})

/**
 * 契约对齐闸门（A8）：路径与 body 必须逐字对应后端 Controller。
 * 旧路径 /dm/update-common、/dm/deactivate 在后端不存在，
 * 一旦回归，静态扫描未必发现，但线上一定是 404。
 */
describe('真实后端契约', () => {
  beforeEach(() => {
    vi.mocked(http.post).mockReset()
  })

  it('通用编辑走 /v1/admin/dm/update，body 与调用方载荷逐字一致', async () => {
    vi.mocked(http.post).mockResolvedValue({ mch_no: 'DM1', note: 'ok' } as never)
    const payload = {
      mch_no: 'DM1',
      short_name: '示例简称',
      contact_name: '张三',
      contact_mobile: '13800000000',
      address: '上海市浦东新区',
      remark: '平台代改'
    }
    await updateDirectCommon(payload, 'k-update')
    expect(http.post).toHaveBeenCalledTimes(1)
    expect(http.post).toHaveBeenCalledWith('/v1/admin/dm/update', payload, {
      idempotencyKey: 'k-update'
    })
  })

  it('停用走 /v1/admin/dm/status，body 精确匹配 DeactivationAdminController.OpenRequest', async () => {
    vi.mocked(http.post).mockResolvedValue({ op_no: 'DO1', status: 'DRAFT', note: 'ok' } as never)
    await deactivateDirect(
      {
        subject_type: 'DM',
        deactivate_type: 'SUSPEND',
        tenant_id: 't601',
        subject_no: 'DM20260001',
        reason_code: DM_SUSPEND_REASON_CODE,
        reason: '商户主动申请停止经营'
      },
      'k-status'
    )
    expect(http.post).toHaveBeenCalledTimes(1)
    expect(http.post).toHaveBeenCalledWith(
      '/v1/admin/dm/status',
      {
        subject_type: 'DM',
        deactivate_type: 'SUSPEND',
        tenant_id: 't601',
        subject_no: 'DM20260001',
        reason_code: 'MERCHANT_APPLY',
        reason: '商户主动申请停止经营'
      },
      { idempotencyKey: 'k-status' }
    )
  })

  it('注销前置校验走 /v1/admin/dm/close 的 query 两参，body 为空', async () => {
    vi.mocked(http.post).mockResolvedValue({ mch_no: 'DM20260001' } as never)
    await checkCloseEligibility('t601', 'DM20260001', 'k-close')
    expect(http.post).toHaveBeenCalledTimes(1)
    expect(http.post).toHaveBeenCalledWith(
      '/v1/admin/dm/close?tenant_id=t601&mch_no=DM20260001',
      undefined,
      { idempotencyKey: 'k-close' }
    )
  })

  it('注销作业单走 /v1/admin/dm/status，deactivate_type 固定 CANCEL', async () => {
    vi.mocked(http.post).mockResolvedValue({ op_no: 'DO2', status: 'DRAFT', note: 'ok' } as never)
    await cancelDirect(
      {
        subject_type: 'DM',
        tenant_id: 't601',
        subject_no: 'DM20260001',
        reason_code: DM_SUSPEND_REASON_CODE,
        reason: '商户申请注销；渠道侧解约证明：CH-123'
      },
      'k-cancel'
    )
    expect(http.post).toHaveBeenCalledTimes(1)
    expect(http.post).toHaveBeenCalledWith(
      '/v1/admin/dm/status',
      {
        subject_type: 'DM',
        deactivate_type: 'CANCEL',
        tenant_id: 't601',
        subject_no: 'DM20260001',
        reason_code: 'MERCHANT_APPLY',
        reason: '商户申请注销；渠道侧解约证明：CH-123'
      },
      { idempotencyKey: 'k-cancel' }
    )
  })

  it('不再暴露六个无后端端点的函数（L3515 不渲染即不留可调用入口）', async () => {
    const api = await import('@/api/dm-admin')
    for (const name of [
      'signDirectChannel',
      'configDirectSettle',
      'configDirectCapability',
      'initDirectAdmin',
      'recoverDirect',
      'fetchDirectDeactivateReadiness'
    ]) {
      expect(name in api).toBe(false)
    }
  })
})
