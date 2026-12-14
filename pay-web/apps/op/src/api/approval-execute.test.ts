import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  canExecute,
  executeHint,
  roleEditable,
  scopeWithin,
  APPROVAL_STATUS_LABEL,
  fetchAccountRows,
  fetchApprovalRecords,
  fetchRoleRows,
  createAccount,
  updateAccount,
  disableAccount,
  resetAccountPassword,
  handoverAccount,
  toAccountRow,
  toApprovalRecord,
  toRoleRow,
  ROLE_WRITE_GAP
} from './approval-execute'
import type { ApprovalRecord, RoleRow } from './approval-execute'
import { http } from './instance'
import { approvalExecuteFixtureRoutes } from './fixtures/approval-execute'

/**
 * 审批「通过 ≠ 执行」两步分离（需求 §3.11、F-12）。
 *
 * 这组测试守的是一条**状态语义**：`APPROVED` 与 `EXECUTED` 是两个状态。
 * 一旦有人把它们合并（很常见的"简化"），审批通过的瞬间对象就变了，
 * 而审批人当时看到的依据可能已经过期——这类错误不会报错，只会让
 * 审批记录与实际状态永久不一致。
 */

vi.mock('./instance', () => ({
  http: { get: vi.fn(), post: vi.fn() }
}))

function approval(status: ApprovalRecord['status'], error: string | null = null): ApprovalRecord {
  return {
    approval_no: 'AP20261209001',
    target_type: 'RATE',
    target_no: 'M202600001',
    target_name: '张三火锅店',
    status,
    applicant: 'sp.a.admin',
    decided_by: status === 'PENDING' ? null : 'admin',
    decided_at: status === 'PENDING' ? null : '2026-12-09T09:00:00+08:00',
    executed_by: status === 'EXECUTED' ? 'ops.wang' : null,
    executed_at: status === 'EXECUTED' ? '2026-12-09T10:00:00+08:00' : null,
    change_summary: '费率 0.38% → 0.36%',
    execute_error: error,
    created_at: '2026-12-09T08:00:00+08:00'
  }
}

describe('审批状态语义', () => {
  it('APPROVED 与 EXECUTED 必须是两个独立状态，不可合并', () => {
    expect(APPROVAL_STATUS_LABEL.APPROVED).toBe('已通过·待执行')
    expect(APPROVAL_STATUS_LABEL.EXECUTED).toBe('已执行')
    expect(APPROVAL_STATUS_LABEL.APPROVED).not.toBe(APPROVAL_STATUS_LABEL.EXECUTED)
  })
})

describe('执行可行性', () => {
  it('只有「已通过·待执行」处于待执行状态', () => {
    expect(canExecute(approval('APPROVED'))).toBe(true)
  })

  it('待审批不能执行——还没批就执行等于绕过审批', () => {
    expect(canExecute(approval('PENDING'))).toBe(false)
    expect(executeHint(approval('PENDING'))).toContain('尚未审批')
  })

  it('已驳回不能执行', () => {
    expect(canExecute(approval('REJECTED'))).toBe(false)
  })

  it('已执行不能重复执行', () => {
    expect(canExecute(approval('EXECUTED'))).toBe(false)
    expect(executeHint(approval('EXECUTED'))).toContain('无需重复执行')
  })

  it('执行失败保留原因，并说明重试由下游完成而非本页', () => {
    const failed = approval('EXECUTE_FAILED', '目标费率版本已被他人修改（request_id：req-x）')
    expect(canExecute(failed)).toBe(true)
    expect(executeHint(failed)).toContain('目标费率版本已被他人修改')
    expect(executeHint(failed)).toContain('不会重复生效')
    expect(executeHint(failed)).toContain('本页不提供执行入口')
  })

  it('已通过的提示必须说清"尚未变更"且不给本页执行入口', () => {
    const text = executeHint(approval('APPROVED'))
    expect(text).toContain('尚未变更')
    expect(text).toContain('下游业务系统')
    expect(text).toContain('本页不提供执行入口')
  })

  it('每种状态都给出可读说明，不出现空白提示', () => {
    const statuses: ApprovalRecord['status'][] = [
      'PENDING',
      'APPROVED',
      'REJECTED',
      'EXECUTED',
      'EXECUTE_FAILED'
    ]
    for (const status of statuses) {
      expect(executeHint(approval(status)).length).toBeGreaterThan(0)
    }
  })
})

describe('账号数据域约束', () => {
  it('平台可以建任意数据域账号', () => {
    expect(scopeWithin('PLATFORM', 'PLATFORM')).toBe(true)
    expect(scopeWithin('PLATFORM', 'SERVICE_PROVIDER')).toBe(true)
    expect(scopeWithin('PLATFORM', 'MERCHANT')).toBe(true)
    expect(scopeWithin('PLATFORM', 'DIRECT_MERCHANT')).toBe(true)
  })

  it('服务商只能建本域账号——不能给自己建平台账号来自升权限', () => {
    expect(scopeWithin('SERVICE_PROVIDER', 'SERVICE_PROVIDER')).toBe(true)
    expect(scopeWithin('SERVICE_PROVIDER', 'PLATFORM')).toBe(false)
    expect(scopeWithin('SERVICE_PROVIDER', 'MERCHANT')).toBe(false)
  })

  it('商户不能建服务商或平台账号', () => {
    expect(scopeWithin('MERCHANT', 'MERCHANT')).toBe(true)
    expect(scopeWithin('MERCHANT', 'SERVICE_PROVIDER')).toBe(false)
    expect(scopeWithin('MERCHANT', 'PLATFORM')).toBe(false)
  })

  it('未知数据域一律拒绝（不默认放行）', () => {
    expect(scopeWithin('SOMETHING', 'SOMETHING')).toBe(false)
    expect(scopeWithin('PLATFORM', 'UNKNOWN')).toBe(false)
  })
})

describe('角色可编辑性', () => {
  function role(builtin: boolean): RoleRow {
    return {
      role_code: 'R_SP_OPS',
      role_name: '服务商运营',
      data_scope: 'SERVICE_PROVIDER',
      permission_count: 12,
      builtin,
      account_count: 3,
      status: 'ACTIVE'
    }
  }

  it('内置角色不可改权限，并说明后果', () => {
    const result = roleEditable(role(true))
    expect(result.editable).toBe(false)
    // 只说"不可改"不够，必须说清改了会怎样
    expect(result.reason).toContain('静默获得新能力')
  })

  it('自定义角色可编辑', () => {
    expect(roleEditable(role(false)).editable).toBe(true)
  })

  it('写能力缺口有可归因说明（不是静默隐藏按钮）', () => {
    expect(ROLE_WRITE_GAP).toContain('没有创建、编辑与删除接口')
  })
})

describe('后端真实路径', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
    vi.mocked(http.post).mockReset()
    vi.mocked(http.get).mockResolvedValue([])
    vi.mocked(http.post).mockResolvedValue({} as never)
  })

  it('三个列表都走实测端点，不带 /list 或 /records 后缀', async () => {
    await fetchAccountRows()
    await fetchRoleRows()
    await fetchApprovalRecords('APPROVED')

    expect(vi.mocked(http.get).mock.calls[0]?.[0]).toBe('/v1/admin/govern/accounts')
    expect(vi.mocked(http.get).mock.calls[1]?.[0]).toBe('/v1/admin/govern/roles')
    expect(vi.mocked(http.get).mock.calls[2]?.[0]).toBe('/v1/admin/govern/approvals')
    for (const call of vi.mocked(http.get).mock.calls) {
      expect(call[0]).not.toContain('/list')
      expect(call[0]).not.toContain('/records')
    }
  })

  it('账号编辑走 /accounts/edit，其余四个写操作路径不变', async () => {
    await updateAccount({ account_no: 'U001', real_name: '张三' }, 'k1')
    await createAccount(
      {
        login_name: 'zhangsan',
        real_name: '张三',
        mobile: '13800000000',
        subject_no: 'SP1',
        role_code: 'R_SP_ADMIN',
        data_scope: 'SERVICE_PROVIDER'
      },
      'k2'
    )
    await disableAccount({ account_no: 'U001', reason: '离职' }, 'k3')
    await resetAccountPassword('U001', 'k4')
    await handoverAccount(
      { from_account_no: 'U001', to_account_no: 'U002', reason: '离职交接' },
      'k5'
    )

    expect(vi.mocked(http.post).mock.calls.map((call) => call[0])).toEqual([
      '/v1/admin/govern/accounts/edit',
      '/v1/admin/govern/accounts/create',
      '/v1/admin/govern/accounts/disable',
      '/v1/admin/govern/accounts/reset-password',
      '/v1/admin/govern/accounts/handover'
    ])
  })

  it('没有执行接口：审批列表之后不会发出 /approvals/execute 请求', async () => {
    await fetchApprovalRecords()
    expect(vi.mocked(http.post).mock.calls.map((call) => call[0])).not.toContain(
      '/v1/admin/govern/approvals/execute'
    )
  })
})

describe('fixtures 旧路径别名', () => {
  it('旧路径与新路径共用同一 handler，API 层仍只走真实路径', () => {
    const pairs = [
      ['GET', '/v1/admin/govern/approvals/records', '/v1/admin/govern/approvals'],
      ['GET', '/v1/admin/govern/accounts/list', '/v1/admin/govern/accounts'],
      ['POST', '/v1/admin/govern/accounts/update', '/v1/admin/govern/accounts/edit'],
      ['GET', '/v1/admin/govern/roles/list', '/v1/admin/govern/roles']
    ] as const
    for (const [method, legacy, current] of pairs) {
      const alias = approvalExecuteFixtureRoutes.find(
        (route) => route.method === method && route.path === legacy
      )
      const real = approvalExecuteFixtureRoutes.find(
        (route) => route.method === method && route.path === current
      )
      expect(alias, `缺少旧路径别名 ${method} ${legacy}`).toBeTruthy()
      expect(real, `缺少真实路径 ${method} ${current}`).toBeTruthy()
      expect(alias?.handler).toBe(real?.handler)
    }
    for (const call of vi.mocked(http.get).mock.calls) {
      expect(call[0]).not.toContain('/list')
      expect(call[0]).not.toContain('/records')
    }
  })
})

describe('响应适配', () => {
  it('后端 APPROVED_PENDING_EXEC 与 APPROVED 都映射为「已通过·待执行」', () => {
    expect(
      toApprovalRecord({
        approval_no: 'APV1',
        biz_type: 'RATE_CHANGE',
        title: '费率变更',
        status: 'APPROVED_PENDING_EXEC',
        submitter: 'ops.wang',
        submitted_at: '2026-12-09T08:00:00+08:00'
      }).status
    ).toBe('APPROVED')
    expect(APPROVAL_STATUS_LABEL[toApprovalRecord({ status: 'APPROVED' }).status]).toBe(
      '已通过·待执行'
    )
  })

  it('账号分页信封与 camelCase Map 都能收敛为统一视图模型', () => {
    vi.mocked(http.get).mockResolvedValueOnce({
      list: [
        {
          userNo: 'U0002',
          loginName: 'sp.a.admin',
          displayName: 'A 服务商管理员',
          mobileMask: '139****0002',
          tenantId: 'SP20260001',
          roles: ['SP_ADMIN'],
          ownerType: 'SERVICE_PROVIDER',
          status: 'ACTIVE',
          createdAt: '2026-03-01T00:00:00+08:00'
        }
      ],
      total: 1,
      has_more: false
    })
    return fetchAccountRows().then((rows) => {
      expect(rows).toHaveLength(1)
      expect(rows[0]).toMatchObject({
        account_no: 'U0002',
        login_name: 'sp.a.admin',
        real_name: 'A 服务商管理员',
        role_code: 'SP_ADMIN',
        data_scope: 'SERVICE_PROVIDER'
      })
      expect(toAccountRow({ account_no: 'U003', login_name: 'legacy' }).account_no).toBe('U003')
    })
  })

  it('角色 Map 的 camelCase 键与 snake_case 键都能收敛', () => {
    expect(toRoleRow({ roleCode: 'ADMIN', roleName: '平台管理员', builtin: true, permissionCount: 263 })).toMatchObject({
      role_code: 'ADMIN',
      role_name: '平台管理员',
      permission_count: 263,
      builtin: true
    })
    expect(toRoleRow({ role_code: 'CUSTOM', builtin: false, account_count: 2 }).account_count).toBe(
      2
    )
  })
})
