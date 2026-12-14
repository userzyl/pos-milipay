import { describe, expect, it } from 'vitest'
import { approvalExecuteFixtureRoutes } from './approval-execute'
import { dmAdminFixtureRoutes } from './dm-admin'
import { spOnboardFixtureRoutes } from './sp-onboard'

/**
 * fixtures 的拦截逻辑验证。
 *
 * 为什么要测 fixtures：它是"充当后端"的那一层。如果 fixtures 对危险动作一律放行，
 * 页面看起来一切正常，但我们其实从没验证过"后端会不会拦"。
 * 这里直接把 fixtures 当被测对象，逐条确认硬门真的会拒。
 */

interface Req {
  query: Map<string, string>
  body: unknown
}

function findRoute(
  routes: readonly { method: string; path: string; handler: (req: never) => unknown }[],
  method: string,
  path: string
) {
  const route = routes.find((item) => item.method === method && item.path === path)
  if (!route) throw new Error(`未找到 ${method} ${path}`)
  return route
}

function call(
  routes: readonly { method: string; path: string; handler: (req: never) => unknown }[],
  method: string,
  path: string,
  body: unknown = null,
  query: Record<string, string> = {}
): { data?: unknown; code?: string; message?: string } {
  const route = findRoute(routes, method, path)
  const req: Req = { query: new Map(Object.entries(query)), body }
  return route.handler(req as never) as { data?: unknown; code?: string; message?: string }
}

describe('服务商入驻 fixtures 拦截', () => {
  it('建档时不给出 A 路径的会被拒（平台只建 A）', () => {
    const res = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/submit', {
      sp_name: '测试服务商',
      license_no: '91110000MA001',
      legal_name: '张三',
      contact_mobile: '13800000000',
      path: 'B'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('A 商务')
  })

  it('建档成功但前置未齐，状态是 PENDING 而不是 ACTIVE', () => {
    const res = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/submit', {
      sp_name: '测试服务商甲',
      license_no: '91110000MA002',
      legal_name: '李四',
      contact_mobile: '13800000001',
      path: 'A'
    })
    const data = res.data as { status: string; capability_note: string }
    expect(data.status).toBe('PENDING')
    // 必须明确告知"能登录但不能代客进件"
    expect(data.capability_note).toContain('不能代客进件')
  })

  it('前置未齐时置启用必须被拒，并点名缺什么', () => {
    const created = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/submit', {
      sp_name: '测试服务商乙',
      license_no: '91110000MA003',
      legal_name: '王五',
      contact_mobile: '13800000002',
      path: 'A'
    })
    const spNo = (created.data as { sp_no: string }).sp_no
    const res = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/activate', {
      sp_no: spNo
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('合同')
    expect(res.message).toContain('费率确认书')
  })

  it('未分配渠道也不能启用', () => {
    const created = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/submit', {
      sp_name: '测试服务商丙',
      license_no: '91110000MA004',
      legal_name: '赵六',
      contact_mobile: '13800000003',
      path: 'A'
    })
    const spNo = (created.data as { sp_no: string }).sp_no
    call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/prerequisites', {
      sp_no: spNo,
      contract_effective: true,
      rate_confirm_effective: true,
      deposit_rule_configured: true
    })
    const res = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/activate', {
      sp_no: spNo
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('未分配渠道')
  })

  it('前置齐备 + 已分配渠道后可以启用', () => {
    const created = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/submit', {
      sp_name: '测试服务商丁',
      license_no: '91110000MA005',
      legal_name: '钱七',
      contact_mobile: '13800000004',
      path: 'A'
    })
    const spNo = (created.data as { sp_no: string }).sp_no
    call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/prerequisites', {
      sp_no: spNo,
      contract_effective: true,
      rate_confirm_effective: true,
      deposit_rule_configured: true
    })
    call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/assign', {
      sp_no: spNo,
      channel_codes: ['WXPAY'],
      source_nos: ['A-001']
    })
    const res = call(spOnboardFixtureRoutes, 'POST', '/v1/admin/sp/onboard/activate', {
      sp_no: spNo
    })
    expect(res.code).toBeUndefined()
    expect((res.data as { status: string }).status).toBe('ACTIVE')
  })

  it('转正四项不齐被拒，并列出缺项', () => {
    const res = call(spOnboardFixtureRoutes, 'POST', '/v1/sp/onboard/convert')
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('费率确认书')
  })
})

describe('直连商户 fixtures 拦截', () => {
  /** 与 DeactivationAdminController.OpenRequest 逐字对齐的停用载荷。 */
  function openReq(mchNo: string, tenantId: string, reason: string, reasonCode = 'MERCHANT_APPLY') {
    return {
      subject_type: 'DM',
      deactivate_type: 'SUSPEND',
      tenant_id: tenantId,
      subject_no: mchNo,
      reason_code: reasonCode,
      reason,
      approval_no: ''
    }
  }

  /*
   * 归属标识（哨兵值）四组判定 —— R8.1-9 修复后必须有这四条。
   *
   * 为什么单独列四组而不是一条：这条硬规则曾因"只在字段存在时校验"而永久放行（P0）。
   * 四组分别锁住"缺省 / 合法 / 非 0 / 空串"四种输入，任何一组的回归都能立刻被发现。
   */
  it('归属标识缺省（未申报）必须拒绝建档', () => {
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/create', {
      mch_name: '测试直连（缺申报）',
      license_no: '91310000MA000',
      legal_name: '张三',
      category_code: 'RESTAURANT',
      settle_account_name: '测试直连（缺申报）',
      settle_account_mask: '6222****0000'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('owner_sp_no')
    // 说明必须点出"缺省≠合法"，否则调用方会以为是必填项漏填而已。
    expect(res.message).toContain('不替你默认')
  })

  it('归属标识显式传 0 才允许建档', () => {
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/create', {
      owner_sp_no: 0,
      mch_name: '测试直连（申报 0）',
      license_no: '91310000MA01A',
      legal_name: '张三',
      category_code: 'RETAIL',
      settle_account_name: '测试直连（申报 0）',
      settle_account_mask: '6222****0001'
    })
    expect(res.code).toBeUndefined()
    expect((res.data as { status: string }).status).toBe('PENDING_SIGN')
  })

  it('归属标识传非 0（服务商号）必须拒绝', () => {
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/create', {
      mch_name: '测试直连',
      license_no: '91310000MA001',
      legal_name: '张三',
      category_code: 'RESTAURANT',
      settle_account_name: '测试直连',
      settle_account_mask: '6222****1234',
      owner_sp_no: 'SP20260001'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('归属标识必须为 0')
    expect(res.message).toContain('SP20260001')
  })

  it('归属标识传空串必须拒绝（Number("") === 0 不能当作合法 0）', () => {
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/create', {
      owner_sp_no: '',
      mch_name: '测试直连（空串）',
      license_no: '91310000MA01B',
      legal_name: '张三',
      category_code: 'RETAIL',
      settle_account_name: '测试直连（空串）',
      settle_account_mask: '6222****0002'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('不能为空')
  })

  it('后端无 dm/settle-config：fixtures 不再提供独立结算伪端点', () => {
    // 按 L3515「不可用即不显示」：路由都不存在，页面自然不能渲染可提交的步骤。
    expect(() => findRoute(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/settle-config')).toThrow(
      '未找到'
    )
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/create', {
      owner_sp_no: 0,
      mch_name: '测试直连乙',
      license_no: '91310000MA002',
      legal_name: '李四',
      category_code: 'RETAIL',
      settle_account_name: '测试直连乙',
      settle_account_mask: '6222****5678'
    })
    expect(res.code).toBeUndefined()
    expect((res.data as { status: string }).status).toBe('PENDING_SIGN')
  })

  it('后端无 dm/capability：fixtures 不再提供能力开通伪端点', () => {
    expect(() => findRoute(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/capability')).toThrow(
      '未找到'
    )
    expect(() => findRoute(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/sign')).toThrow('未找到')
  })

  it('停用时合单仍开启会被拒（dm/status 的 OpenRequest）', () => {
    // DM20260002 预置为合单已开；后端 doOpen 对 DM 强制关合单。
    const res = call(
      dmAdminFixtureRoutes,
      'POST',
      '/v1/admin/dm/status',
      openReq('DM20260002', 't602', '商户主动申请停止经营')
    )
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('合单能力仍开启')
  })

  it('注销前置校验必须带 query 两参（后端 DirectMerchantAdminController:136）', () => {
    // 后端 /dm/close 是 @RequestParam 前置校验，不再收 body；缺参必须被拒。
    const missing = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/close', null)
    expect(missing.code).toBeTruthy()
    expect(missing.message).toContain('tenant_id')
    // 带 query 通过校验后返回 DirectView，不直接改状态。
    const okRes = call(
      dmAdminFixtureRoutes,
      'POST',
      '/v1/admin/dm/close',
      null,
      { tenant_id: 't601', mch_no: 'DM20260001' }
    )
    expect(okRes.code).toBeFalsy()
    expect((okRes.data as { mch_no: string }).mch_no).toBe('DM20260001')
  })

  it('直接改主体名称会被拒', () => {
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/update', {
      mch_no: 'DM20260001',
      mch_name: '换个主体名'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('主体信息只能平台审批后改')
  })

  it('建档成功后的状态是 PENDING_SIGN，不是 ACTIVE', () => {
    // 需求 §7.1.1 硬规则 2 的直接验收：建档只是拿到档案，签约前发不出交易。
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/create', {
      owner_sp_no: 0,
      mch_name: '测试直连丁',
      license_no: '91310000MA004',
      legal_name: '赵六',
      category_code: 'RETAIL',
      settle_account_name: '测试直连丁',
      settle_account_mask: '6222****4321'
    })
    expect(res.code).toBeUndefined()
    expect((res.data as { status: string }).status).toBe('PENDING_SIGN')
    expect((res.data as { next_step: string }).next_step).toContain('渠道签约')
  })

  it('停用被在途合单与未结退款阻断时，逐条列出笔数', () => {
    // DM20260002 预置为"合单已开 + 3 笔在途 + 1 笔未结退款"，
    // 用来复现需求 §7.1 验收第 4 条：停用前必须逐笔处理，不能整体勾选。
    const res = call(
      dmAdminFixtureRoutes,
      'POST',
      '/v1/admin/dm/status',
      openReq('DM20260002', 't602', '商户申请停用')
    )
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('合单能力仍开启')
    expect(res.message).toContain('在途合单 3 笔')
    expect(res.message).toContain('未结退款 1 笔')
  })

  it('停用原因不足 5 个字被拒', () => {
    const res = call(
      dmAdminFixtureRoutes,
      'POST',
      '/v1/admin/dm/status',
      openReq('DM20260001', 't601', '停用')
    )
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('至少 5 个字')
  })

  it('dm/status 载荷缺 reason_code 被拒（OpenRequest 必填）', () => {
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/status', {
      subject_type: 'DM',
      deactivate_type: 'SUSPEND',
      tenant_id: 't601',
      subject_no: 'DM20260001',
      reason: '商户主动申请停止经营'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('原因码必填')
  })

  it('注销 CANCEL 作业单遇在途合单被拒（注销不等清零）', () => {
    // 真正的状态变更走 /dm/status 的 CANCEL 作业单；在途闸门在那里把关。
    const res = call(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/status', {
      ...openReq('DM20260002', 't602', '商户申请注销'),
      deactivate_type: 'CANCEL'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('在途合单')
  })

  it('后端无 dm/settle-config：保证金规则不再有可调用的伪端点', () => {
    // 原用例校验"保证金非正整数分被拒"，但该规则依附的端点后端不存在。
    // 现在把断言前移到 L3515：端点整体不提供，页面也不会渲染保证金输入。
    expect(() => findRoute(dmAdminFixtureRoutes, 'POST', '/v1/admin/dm/settle-config')).toThrow(
      '未找到'
    )
  })

  it('dm/status 成功只开作业单（DRAFT），不直接改主体状态', () => {
    const res = call(
      dmAdminFixtureRoutes,
      'POST',
      '/v1/admin/dm/status',
      openReq('DM20260001', 't601', '商户主动申请停止经营')
    )
    expect(res.code).toBeUndefined()
    const order = res.data as { status: string; stage: number; op_no: string }
    expect(order.status).toBe('DRAFT')
    expect(order.stage).toBe(1)
    expect(order.op_no).toContain('DM20260001')
    expect((res.data as { note: string }).note).toContain('审批通过')
  })
})

describe('审批执行 fixtures：通过 ≠ 执行', () => {
  it('待审批的单不能执行', () => {
    const res = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/approvals/execute', {
      approval_no: 'AP20261209002'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('尚未审批通过')
  })

  it('审批通过后对象不变，只有 execute 才回写', () => {
    // AP20261209002 初始为 PENDING
    const decided = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/approvals/decide', {
      approval_no: 'AP20261209002',
      decision: 'APPROVE',
      comment: '额度合理，同意'
    })
    const afterDecide = decided.data as { status: string; target_current_value: string }
    // 通过后状态变 APPROVED，但目标值必须还是原值
    expect(afterDecide.status).toBe('APPROVED')
    expect(afterDecide.target_current_value).toBe('50000.00')

    const executed = call(
      approvalExecuteFixtureRoutes,
      'POST',
      '/v1/admin/govern/approvals/execute',
      { approval_no: 'AP20261209002' }
    )
    const result = executed.data as { before: string; after: string; status: string }
    expect(result.before).toBe('50000.00')
    expect(result.after).toBe('80000.00')
    expect(result.status).toBe('EXECUTED')
  })

  it('执行失败后状态为 EXECUTE_FAILED，可重试', () => {
    const res = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/approvals/execute', {
      approval_no: 'AP20261209003'
    })
    const data = res.data as { status: string; execute_error: string }
    expect(data.status).toBe('EXECUTE_FAILED')
    expect(data.execute_error).toContain('request_id')
  })

  it('审批意见不足 2 字被拒（留档要能说明依据）', () => {
    const res = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/approvals/decide', {
      approval_no: 'AP20261209002',
      decision: 'REJECT',
      comment: '不'
    })
    expect(res.code).toBeTruthy()
  })
})

describe('账号角色 fixtures 拦截', () => {
  it('不能创建平台数据域账号（防自升权限）', () => {
    const res = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/accounts/create', {
      login_name: 'hacker',
      real_name: '越权者',
      role_code: 'R_PLATFORM_ADMIN',
      data_scope: 'PLATFORM',
      subject_no: 'SP20260001'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('不能创建平台数据域账号')
  })

  it('重置密码返回一次性新密码', () => {
    const res = call(
      approvalExecuteFixtureRoutes,
      'POST',
      '/v1/admin/govern/accounts/reset-password',
      { account_no: 'U002' }
    )
    const data = res.data as { new_password: string; note: string }
    expect(data.new_password).toBeTruthy()
    expect(data.note).toContain('只显示这一次')
  })

  it('交接目标不能是自己', () => {
    const res = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/accounts/handover', {
      from_account_no: 'U002',
      to_account_no: 'U002',
      reason: '测试'
    })
    expect(res.code).toBeTruthy()
  })

  it('内置角色不可改权限', () => {
    const res = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/roles/update', {
      role_code: 'R_SP_ADMIN',
      role_name: '服务商管理员',
      permissions: ['sp.profile.read', 'sp.profile.write']
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('内置角色不可修改权限')
  })

  it('有账号在用的角色不可删除', () => {
    const res = call(approvalExecuteFixtureRoutes, 'POST', '/v1/admin/govern/roles/delete', {
      role_code: 'R_SP_ADMIN'
    })
    expect(res.code).toBeTruthy()
  })
})
