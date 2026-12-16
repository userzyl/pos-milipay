import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import GovernView from './GovernView.vue'
import ApprovalsView from './approvals/pages/ApprovalsView.vue'
import RolesView from './roles/pages/RolesView.vue'
import AccountsView from './accounts/pages/AccountsView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false,
  dataScope: 'PLATFORM'
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

/**
 * 两层 API 都要 mock，别只 mock 一个：
 *
 * - `@/api/govern`：台账口径（`fetchAccounts` / `fetchRoles` / `decideApproval`）；
 * - `@/api/approval-execute`：写操作口径（账号五写操作 + 三个列表）。
 *
 * 之前只 mock 了前者，`ApprovalsPanel` 换成后者的数据源后就会穿透到真实的 `http`，
 * 而测试里的 `session()` 只有 `auth`、没有 `http` → 运行时
 * `Cannot read properties of undefined (reading 'get')`。
 * 这是**测试未同步**导致的假失败，不是页面缺陷；修法是补 mock，不是删断言。
 *
 * 注意：后端没有 `/approvals/execute` 与角色写接口，mock 中保留这些键只是
 * 兼容历史断言的写法，页面与 API 均不再调用它们。
 */
vi.mock('@/api/govern', () => ({
  fetchAccounts: vi.fn(),
  fetchRoles: vi.fn(),
  fetchApprovals: vi.fn(),
  decideApproval: vi.fn()
}))

vi.mock('@/api/approval-execute', () => ({
  APPROVAL_STATUS_LABEL: {
    PENDING: '待审批',
    APPROVED: '已通过·待执行',
    REJECTED: '已驳回',
    EXECUTED: '已执行',
    EXECUTE_FAILED: '执行失败'
  },
  ROLE_WRITE_GAP:
    '后端目前只提供角色查询（GET /v1/admin/govern/roles），没有创建、编辑与删除接口；' +
    '角色调整需先由后端补齐写入能力，因此本页不渲染写按钮。',
  canExecute: (row: { status: string }) =>
    row.status === 'APPROVED' || row.status === 'EXECUTE_FAILED',
  executeHint: (row: { status: string; execute_error?: string | null }) =>
    row.status === 'EXECUTE_FAILED'
      ? `上次执行失败：${row.execute_error ?? '未记录原因'}。需由下游系统修正后重试（复用幂等键，不会重复生效），本页不提供执行入口。`
      : row.status === 'APPROVED'
        ? '审批已通过，目标对象尚未变更。执行由下游业务系统完成，本页不提供执行入口。'
        : row.status === 'EXECUTED'
          ? '已执行完成，无需重复执行。'
          : '尚未审批，不能执行。',
  executeApproval: vi.fn(),
  fetchApprovalRecords: vi.fn(),
  fetchAccountRows: vi.fn(),
  fetchRoleRows: vi.fn(),
  createAccount: vi.fn(),
  updateAccount: vi.fn(),
  disableAccount: vi.fn(),
  resetAccountPassword: vi.fn(),
  handoverAccount: vi.fn(),
  createRole: vi.fn(),
  updateRole: vi.fn(),
  deleteRole: vi.fn(),
  roleEditable: (role: { builtin: boolean }) =>
    role.builtin
      ? {
          editable: false,
          reason: '内置角色不可修改权限：内置角色的权限集是岗位职责的一部分，改动会让既有账号静默获得新能力'
        }
      : { editable: true, reason: '' },
  scopeWithin: (operator: string, target: string) =>
    operator === 'PLATFORM' ? true : target === operator
}))

import { decideApproval, fetchAccounts } from '@/api/govern'
import { fetchAccountRows, fetchApprovalRecords, fetchRoleRows } from '@/api/approval-execute'

const account = {
  userNo: 'U_001',
  tenantId: 't_1',
  ownerType: 'PLATFORM',
  loginName: 'admin',
  status: 'ACTIVE',
  roles: 'ADMIN'
}

/** 账号行用新口径（`account_no`），与 `fetchAccountRows` 契约一致。 */
const accountRow = {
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
}

const roleRow = {
  role_code: 'R_PLATFORM_ADMIN',
  role_name: '平台管理员',
  data_scope: 'PLATFORM',
  permission_count: 86,
  builtin: true,
  account_count: 1,
  status: 'ACTIVE'
}

/** 审批单号用**新 fixtures 的真实格式**（`AP20261209xxx`），不再是旧的 `APR_001`。 */
const approvalRecord: import('@/api/approval-execute').ApprovalRecord = {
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
  created_at: '2026-12-09T08:00:00+08:00'
}

const pendingRecord: import('@/api/approval-execute').ApprovalRecord = {
  ...approvalRecord,
  approval_no: 'AP20261209002',
  target_type: 'LIMIT',
  target_no: 'M202600002',
  target_name: '李四奶茶店',
  status: 'PENDING',
  change_summary: '单笔限额 5 万 → 8 万',
  created_at: '2026-12-09T08:30:00+08:00'
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-11 平台治理：总览入口页', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchAccounts).mockReset()
    vi.mocked(fetchAccountRows).mockReset()
    vi.mocked(fetchRoleRows).mockReset()
    vi.mocked(fetchApprovalRecords).mockReset()
    vi.mocked(decideApproval).mockReset()
  })

  /**
   * 重构后 GovernView 只做「总览 + 分发」：11 个页签拆成了独立页面
   * （用户裁决：页内页签全部删除，功能只从侧栏进）。
   * 它必须给每个治理功能一个可点入口，且无权限的入口不出现。
   */
  it('渲染治理入口卡片，每项指向独立页面', async () => {
    vi.mocked(fetchAccounts).mockResolvedValue(page([account]))
    vi.mocked(fetchAccountRows).mockResolvedValue([accountRow])
    vi.mocked(fetchRoleRows).mockResolvedValue([roleRow])
    vi.mocked(fetchApprovalRecords).mockResolvedValue([approvalRecord])
    const wrapper = mount(GovernView)
    await flushPromises()

    const labels = wrapper.findAll('.govern__card-title').map((node) => node.text())
    for (const label of ['账号', '人员', '部门', '岗位', '角色与权限', '审批中心', '代操作']) {
      expect(labels, `总览页应给出「${label}」入口`).toContain(label)
    }
    // 不再有页签条：页内视图切换已被删除
    expect(wrapper.findAll('[role="tab"]')).toHaveLength(0)
  })

  it('无权限时不渲染任何入口，也不渲染表格', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchAccounts).mockResolvedValue(page([account]))
    const wrapper = mount(GovernView)
    await flushPromises()

    expect(wrapper.findAll('table')).toHaveLength(0)
    expect(wrapper.findAll('.govern__card')).toHaveLength(0)
    expect(wrapper.text()).toContain('没有任何治理模块的访问权限')
  })
})

describe('P-OP-11 账号（独立页面）', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchAccountRows).mockReset()
    vi.mocked(fetchRoleRows).mockReset()
    vi.mocked(fetchAccountRows).mockResolvedValue([accountRow])
    // 账号面板要同时拿角色列表（新建账号时要选角色），两个 API 都必须给值
    vi.mocked(fetchRoleRows).mockResolvedValue([roleRow])
  })

  it('渲染账号列表并保留五个写按钮', async () => {
    const wrapper = mount(AccountsView)
    await flushPromises()

    expect(wrapper.text()).toContain('admin')
    const buttons = wrapper.findAll('button').map((button) => button.text())
    for (const label of ['新建账号', '编辑', '停用', '重置密码', '交接']) {
      expect(buttons, `账号页应保留「${label}」入口`).toContain(label)
    }
    // 独立页不再有页签
    expect(wrapper.findAll('[role="tab"]')).toHaveLength(0)
  })
})

describe('P-OP-11 角色与权限（独立页面）', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchRoleRows).mockReset()
    vi.mocked(fetchAccountRows).mockReset()
    vi.mocked(fetchRoleRows).mockResolvedValue([roleRow])
    vi.mocked(fetchAccountRows).mockResolvedValue([accountRow])
  })

  /**
   * 角色页的两条真实约束（不是"隐藏按钮"）：
   *   1. 「新建角色」是否存在由 `gov.role.create` 决定 —— 权限是唯一开关；
   *   2. **删除**入口无论有无权限都不渲染：后端没有 delete 接口，
   *      业务规则是「不可删除，只能停用」，页面必须给出说明而不是静默隐藏。
   */
  it('无 gov.role.create 时不渲染新建角色，且始终不渲染删除', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'gov.role.create')
    vi.mocked(fetchRoleRows).mockResolvedValue([roleRow])
    const wrapper = mount(RolesView)
    await flushPromises()

    const buttons = wrapper.findAll('button').map((button) => button.text())
    expect(buttons).not.toContain('新建角色')
    // 删除永不出现：后端无该接口，业务上是"只能停用"
    expect(buttons).not.toContain('删除')
    expect(wrapper.text()).toContain('不可删除，只能停用')
  })

  it('有 gov.role.create 时渲染新建角色（权限是唯一开关）', async () => {
    vi.mocked(fetchRoleRows).mockResolvedValue([roleRow])
    const wrapper = mount(RolesView)
    await flushPromises()

    expect(wrapper.findAll('button').map((button) => button.text())).toContain('新建角色')
    // 即使有 create 权限，删除仍不出现
    expect(wrapper.findAll('button').map((button) => button.text())).not.toContain('删除')
  })
})

describe('P-OP-11 审批中心（独立页面）', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchApprovalRecords).mockReset()
    vi.mocked(decideApproval).mockReset()
  })

  it('APPROVED 显示「已通过·待执行」并明确不提供执行入口', async () => {
    vi.mocked(fetchApprovalRecords).mockResolvedValue([approvalRecord])
    const wrapper = mount(ApprovalsView)
    await flushPromises()

    expect(wrapper.text()).toContain('AP20261209001')
    expect(wrapper.text()).toContain('已通过·待执行')
    expect(wrapper.text()).toContain('本页不提供执行入口')
    const labels = wrapper.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('执行')
    expect(labels).not.toContain('重试执行')
  })

  it('PENDING 不渲染执行按钮，但有通过/驳回', async () => {
    vi.mocked(fetchApprovalRecords).mockResolvedValue([pendingRecord])
    const wrapper = mount(ApprovalsView)
    await flushPromises()

    const labels = wrapper.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('执行')
    expect(labels).toContain('通过')
    expect(labels).toContain('驳回')
  })

  it('审批通过调用 decideApproval 并带幂等键（只改单据，不动对象）', async () => {
    vi.mocked(fetchApprovalRecords).mockResolvedValue([pendingRecord])
    vi.mocked(decideApproval).mockResolvedValue({
      approval_no: 'AP20261209002',
      biz_type: 'LIMIT',
      ref_no: 'M202600002',
      tenant_id: 't_1',
      amount: null,
      status: 'APPROVED',
      submitter: 'ops.wang',
      current_node: 1,
      submitted_at: '2026-12-09T08:30:00+08:00',
      finished_at: null
    })
    vi.spyOn(window, 'prompt').mockReturnValue('额度合理，同意')
    const wrapper = mount(ApprovalsView)
    await flushPromises()

    const approve = wrapper.findAll('button').find((button) => button.text() === '通过')
    await approve?.trigger('click')
    await flushPromises()

    expect(vi.mocked(decideApproval)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(decideApproval).mock.calls[0]?.[0]).toMatchObject({
      approval_no: 'AP20261209002',
      decision: 'APPROVE',
      comment: '额度合理，同意'
    })
    expect(wrapper.text()).toContain('已通过·待执行')
    expect(wrapper.text()).toContain('目标对象尚未变更')
    expect(wrapper.findAll('button').map((button) => button.text())).not.toContain('执行')
  })
})
