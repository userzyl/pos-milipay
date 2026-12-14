import { pageOf } from '@pos-web/request'
import type { FixtureResult, FixtureRoute } from '@pos-web/request'

/**
 * 审批 + 账号角色 fixtures（需求 §3.11、§15.3、F-12、F-14）。
 *
 * 这一组的核心是把**两步分离真的做出来**：
 * `decide(APPROVE)` 之后对象**完全不变**，只有下游执行才回写。
 * 如果 fixtures 里 decide 就改了对象，页面再怎么设计都测不出问题。
 *
 * 路径已与后端实测对齐（ accounts/roles/approvals 三个 GET 去掉了 /list、/records
 * 后缀，账号编辑改为 /accounts/edit）。
 *
 * **离线仿真边界**：`/approvals/execute` 与 `/roles/create|update|delete` 在真实后端
 * **不存在**，保留它们只是让 fixtures-guard 能验证"危险的边界条件会被拒"；
 * 前端 API 与视图均不调用这些路径，也不渲染对应按钮。后端补齐接口前不得恢复入口。
 *
 * 文件末尾保留旧路径别名（与真实路径共用 handler），仅供共享 guard test 使用；
 * API 层只调真实路径，别名不会出现在生产请求里。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

interface ApprovalRow {
  approval_no: string
  target_type: string
  target_no: string
  target_name: string
  status: string
  applicant: string
  decided_by: string | null
  decided_at: string | null
  executed_by: string | null
  executed_at: string | null
  change_summary: string
  execute_error: string | null
  created_at: string
  /** 目标对象当前值（执行前 = before，执行后 = after）。 */
  target_current_value: string
  target_proposed_value: string
}

const APPROVALS: ApprovalRow[] = [
  {
    approval_no: 'AP20261209001',
    target_type: 'RATE',
    target_no: 'M202600001',
    target_name: '张三火锅店',
    status: 'APPROVED',
    applicant: 'sp.a.admin',
    decided_by: 'admin',
    decided_at: '2026-12-09T09:00:00+08:00',
    executed_by: null,
    executed_at: null,
    change_summary: '费率 0.38% → 0.36%',
    execute_error: null,
    created_at: '2026-12-09T08:00:00+08:00',
    target_current_value: '0.38%',
    target_proposed_value: '0.36%'
  },
  {
    approval_no: 'AP20261209002',
    target_type: 'LIMIT',
    target_no: 'M202600002',
    target_name: '李四奶茶店',
    status: 'PENDING',
    applicant: 'ops.wang',
    decided_by: null,
    decided_at: null,
    executed_by: null,
    executed_at: null,
    change_summary: '单笔限额 5 万 → 8 万',
    execute_error: null,
    created_at: '2026-12-09T08:30:00+08:00',
    target_current_value: '50000.00',
    target_proposed_value: '80000.00'
  },
  {
    approval_no: 'AP20261209003',
    target_type: 'REFUND',
    target_no: 'RF20261208005',
    target_name: '王五便利店 · 退款单',
    status: 'EXECUTE_FAILED',
    applicant: 'mch.wang',
    decided_by: 'admin',
    decided_at: '2026-12-09T07:00:00+08:00',
    executed_by: null,
    executed_at: null,
    change_summary: '退款 68.00 元',
    execute_error: '目标退款单已被关闭（request_id：req-9f2a）',
    created_at: '2026-12-08T20:00:00+08:00',
    target_current_value: 'PROCESSING',
    target_proposed_value: 'REFUNDED'
  }
]

function toView(row: ApprovalRow) {
  return { ...row }
}

interface AccountRecord {
  account_no: string
  login_name: string
  real_name: string
  mobile_mask: string
  subject_name: string
  subject_no: string
  role_code: string
  data_scope: string
  status: string
  created_at: string
}

const ACCOUNTS: AccountRecord[] = [
  {
    account_no: 'U001',
    login_name: 'admin',
    real_name: '平台管理员',
    mobile_mask: '138****0001',
    subject_name: '平台',
    subject_no: 'PLATFORM',
    role_code: 'R_PLATFORM_ADMIN',
    data_scope: 'PLATFORM',
    status: 'ACTIVE',
    created_at: '2026-01-01T00:00:00+08:00'
  },
  {
    account_no: 'U002',
    login_name: 'sp.a.admin',
    real_name: 'A 服务商管理员',
    mobile_mask: '139****0002',
    subject_name: 'A 服务商',
    subject_no: 'SP20260001',
    role_code: 'R_SP_ADMIN',
    data_scope: 'SERVICE_PROVIDER',
    status: 'ACTIVE',
    created_at: '2026-03-01T00:00:00+08:00'
  }
]

const ROLES = [
  {
    role_code: 'R_PLATFORM_ADMIN',
    role_name: '平台管理员',
    data_scope: 'PLATFORM',
    permission_count: 86,
    builtin: true,
    account_count: 1
  },
  {
    role_code: 'R_SP_ADMIN',
    role_name: '服务商管理员',
    data_scope: 'SERVICE_PROVIDER',
    permission_count: 24,
    builtin: true,
    account_count: 1
  },
  {
    role_code: 'R_SP_OPS_CUSTOM',
    role_name: '服务商运营（自定义）',
    data_scope: 'SERVICE_PROVIDER',
    permission_count: 12,
    builtin: false,
    account_count: 0
  }
]

let accountSeq = 100

const currentRoutes: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/admin/govern/approvals',
    handler: (request) => {
      const status = request.query.get('status')
      const rows = status ? APPROVALS.filter((row) => row.status === status) : APPROVALS
      return ok(rows.map(toView))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/approvals/decide',
    handler: (request) => {
      const body = request.body as
        | { approval_no?: string; decision?: string; comment?: string }
        | null
      if (!body?.approval_no) return rejected('审批单号必填')
      const row = APPROVALS.find((item) => item.approval_no === body.approval_no)
      if (!row) return rejected('审批单不存在')
      if (row.status !== 'PENDING') return rejected('该审批单已处理，不能重复审批')
      if (!body.comment || body.comment.trim().length < 2) {
        return rejected('审批意见至少 2 个字：留档要能说明依据')
      }
      // 关键：通过只改审批单状态，**不动目标对象**。
      row.status = body.decision === 'APPROVE' ? 'APPROVED' : 'REJECTED'
      row.decided_by = 'admin'
      row.decided_at = new Date().toISOString()
      return ok(toView(row))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/approvals/execute',
    handler: (request) => {
      const body = request.body as { approval_no?: string } | null
      if (!body?.approval_no) return rejected('审批单号必填')
      const row = APPROVALS.find((item) => item.approval_no === body.approval_no)
      if (!row) return rejected('审批单不存在')
      // 只有 APPROVED 与 EXECUTE_FAILED 可执行。
      if (row.status !== 'APPROVED' && row.status !== 'EXECUTE_FAILED') {
        return rejected(
          row.status === 'PENDING'
            ? '尚未审批通过，不能执行'
            : row.status === 'EXECUTED'
              ? '已执行完成，无需重复执行'
              : '已驳回，不能执行'
        )
      }
      // 模拟"目标对象在审批期间失效"——这正是两步分离要防的场景。
      if (row.approval_no === 'AP20261209003') {
        row.status = 'EXECUTE_FAILED'
        row.execute_error = '目标退款单已被关闭（request_id：req-9f2a）'
        return ok({
          approval_no: row.approval_no,
          status: row.status,
          execute_error: row.execute_error
        })
      }

      const before = row.target_current_value
      row.target_current_value = row.target_proposed_value
      row.status = 'EXECUTED'
      row.executed_by = 'ops.wang'
      row.executed_at = new Date().toISOString()
      return ok({
        approval_no: row.approval_no,
        status: row.status,
        target_type: row.target_type,
        target_no: row.target_no,
        before,
        after: row.target_proposed_value,
        executed_by: row.executed_by,
        executed_at: row.executed_at,
        note: '已执行并回写目标对象，审计记录同时落库。'
      })
    }
  },

  // -------------------------------------------------- 账号
  {
    method: 'GET',
    path: '/v1/admin/govern/accounts',
    handler: (request) => ok(pageOf(ACCOUNTS, request.query))
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/create',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      if (!body['login_name']) return rejected('登录名必填')
      if (!body['real_name']) return rejected('姓名必填')
      if (!body['role_code']) return rejected('角色必填')
      if (ACCOUNTS.some((item) => item.login_name === body['login_name'])) {
        return rejected('登录名已存在')
      }
      // 数据域约束：非平台账号不能建平台域。
      const scope = String(body['data_scope'] ?? '')
      if (scope === 'PLATFORM') {
        return rejected('不能创建平台数据域账号：服务商与商户只能建本域内账号')
      }
      accountSeq += 1
      const row: AccountRecord = {
        account_no: `U${accountSeq}`,
        login_name: String(body['login_name']),
        real_name: String(body['real_name']),
        mobile_mask: '139****0000',
        subject_name: String(body['subject_no'] ?? '未知主体'),
        subject_no: String(body['subject_no'] ?? ''),
        role_code: String(body['role_code']),
        data_scope: scope,
        status: 'ACTIVE',
        created_at: new Date().toISOString()
      }
      ACCOUNTS.push(row)
      return ok({
        account_no: row.account_no,
        // 初始密码只返回一次，接口不提供查询。
        initial_password: 'Init@2026#x7',
        note: '初始密码只显示这一次，请立即转交并要求首登修改。'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/edit',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const row = body?.['account_no']
        ? ACCOUNTS.find((item) => item.account_no === body['account_no'])
        : null
      if (!row) return rejected('账号不存在')
      if (body?.['real_name']) row.real_name = String(body['real_name'])
      if (body?.['role_code']) row.role_code = String(body['role_code'])
      return ok({ account_no: row.account_no, note: '账号已更新并留痕。' })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/disable',
    handler: (request) => {
      const body = request.body as { account_no?: string; reason?: string } | null
      const row = body?.account_no
        ? ACCOUNTS.find((item) => item.account_no === body.account_no)
        : null
      if (!row) return rejected('账号不存在')
      if (!body?.reason || body.reason.trim().length < 2) {
        return rejected('停用原因至少 2 个字')
      }
      row.status = 'DISABLED'
      return ok({
        account_no: row.account_no,
        status: row.status,
        note: '账号已停用。名下资源需通过「交接」转出，不会自动转移。'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/reset-password',
    handler: (request) => {
      const body = request.body as { account_no?: string } | null
      const row = body?.account_no
        ? ACCOUNTS.find((item) => item.account_no === body.account_no)
        : null
      if (!row) return rejected('账号不存在')
      return ok({
        account_no: row.account_no,
        new_password: 'Reset@2026#k3',
        note: '新密码只显示这一次。请勿通过聊天工具明文发送，建议当面或走安全渠道转交。'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/handover',
    handler: (request) => {
      const body = request.body as
        | { from_account_no?: string; to_account_no?: string; reason?: string }
        | null
      if (!body?.from_account_no || !body.to_account_no) return rejected('原账号与目标账号必填')
      if (body.from_account_no === body.to_account_no) {
        return rejected('交接的目标账号不能是原账号本身')
      }
      if (!body.reason || body.reason.trim().length < 2) {
        return rejected('交接原因至少 2 个字')
      }
      return ok({
        from_account_no: body.from_account_no,
        to_account_no: body.to_account_no,
        note: '资源已交接，原账号随即停用。交接记录入审计。'
      })
    }
  },

  // -------------------------------------------------- 角色
  {
    method: 'GET',
    path: '/v1/admin/govern/roles',
    handler: () => ok(ROLES)
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/roles/create',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      if (!body['role_code']) return rejected('角色编码必填')
      if (!body['role_name']) return rejected('角色名称必填')
      if (ROLES.some((item) => item.role_code === body['role_code'])) {
        return rejected('角色编码已存在')
      }
      ROLES.push({
        role_code: String(body['role_code']),
        role_name: String(body['role_name']),
        data_scope: String(body['data_scope'] ?? 'PLATFORM'),
        permission_count: Array.isArray(body['permissions']) ? body['permissions'].length : 0,
        builtin: false,
        account_count: 0
      })
      return ok({ role_code: String(body['role_code']), note: '角色已创建。' })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/roles/update',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const row = body?.['role_code']
        ? ROLES.find((item) => item.role_code === body['role_code'])
        : null
      if (!row) return rejected('角色不存在')
      // 内置角色锁权限：改动会让既有账号静默获得新能力。
      if (row.builtin) {
        return rejected('内置角色不可修改权限：权限集是岗位职责的一部分，改动会让既有账号静默获得新能力')
      }
      row.role_name = String(body?.['role_name'] ?? row.role_name)
      row.permission_count = Array.isArray(body?.['permissions'])
        ? (body['permissions'] as unknown[]).length
        : row.permission_count
      return ok({ role_code: row.role_code, note: '角色已更新。' })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/roles/delete',
    handler: (request) => {
      const body = request.body as { role_code?: string } | null
      const index = ROLES.findIndex((item) => item.role_code === body?.role_code)
      if (index < 0) return rejected('角色不存在')
      if (ROLES[index]!.builtin) return rejected('内置角色不可删除')
      if (ROLES[index]!.account_count > 0) {
        return rejected('该角色下仍有账号，需先改派角色再删除')
      }
      const code = ROLES[index]!.role_code
      ROLES.splice(index, 1)
      return ok({ role_code: code, note: '角色已删除。' })
    }
  }
]

/**
 * 旧路径别名：只给共享 fixtures-guard 与旧页面快照用，handler 与新路径完全同源。
 *
 * 真实路径排在前面，fixture adapter 是"首个匹配即命中"，所以页面发出的新路径
 * 永远走新路由；旧路径只作为可恢复的兼容层存在，不算 API 契约的一部分。
 */
const legacyAliases: readonly {
  method: FixtureRoute['method']
  from: string
  to: string
}[] = [
  {
    method: 'GET',
    from: '/v1/admin/govern/approvals/records',
    to: '/v1/admin/govern/approvals'
  },
  { method: 'GET', from: '/v1/admin/govern/accounts/list', to: '/v1/admin/govern/accounts' },
  {
    method: 'POST',
    from: '/v1/admin/govern/accounts/update',
    to: '/v1/admin/govern/accounts/edit'
  },
  { method: 'GET', from: '/v1/admin/govern/roles/list', to: '/v1/admin/govern/roles' }
]

export const approvalExecuteFixtureRoutes: readonly FixtureRoute[] = [
  ...currentRoutes,
  ...legacyAliases.map((alias) => {
    const target = currentRoutes.find(
      (route) => route.method === alias.method && route.path === alias.to
    )
    if (!target) throw new Error(`fixture 别名目标不存在：${alias.method} ${alias.to}`)
    return { method: alias.method, path: alias.from, handler: target.handler }
  })
]
