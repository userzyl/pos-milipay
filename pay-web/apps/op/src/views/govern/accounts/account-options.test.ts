import { describe, expect, it } from 'vitest'
import {
  ACCOUNT_COLUMNS,
  PERMISSION_GROUPS,
  DATA_SCOPE_OPTIONS,
  ONE_TIME_PASSWORD_NOTICE
} from './account-options'
import { accountEmptyText, filterAccounts } from './use-account-actions'

/**
 * 账号面板的口径（需求 §3.11、§15.1，F-14）。
 *
 * 这些断言盯的是**安全边界与文案**，不是渲染结果：
 * 数据域顺序错了会让 `scopeWithin` 判错，空态合并了会让用户去翻筛选项。
 */

const ROWS = [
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
    status: 'DISABLED',
    created_at: '2026-03-01T00:00:00+08:00'
  }
]

describe('账号列表筛选', () => {
  it('无筛选时返回全部', () => {
    expect(filterAccounts(ROWS, { status: '', keyword: '' })).toHaveLength(2)
  })

  it('按状态精确过滤；停用账号不应混入正常列表', () => {
    const active = filterAccounts(ROWS, { status: 'ACTIVE', keyword: '' })
    expect(active).toHaveLength(1)
    expect(active[0]?.login_name).toBe('admin')
  })

  it('关键字匹配登录名/姓名/账号号，且大小写不敏感', () => {
    expect(filterAccounts(ROWS, { status: '', keyword: 'ADMIN' })).toHaveLength(2)
    expect(filterAccounts(ROWS, { status: '', keyword: 'U002' })).toHaveLength(1)
    expect(filterAccounts(ROWS, { status: '', keyword: '服务商管理员' })).toHaveLength(1)
  })

  it('关键字首尾空白不影响匹配', () => {
    expect(filterAccounts(ROWS, { status: '', keyword: '  admin  ' })).toHaveLength(2)
  })
})

describe('空态必须区分两种成因', () => {
  it('有数据但被筛掉时说"条件太窄"，并指出账号本身是有的', () => {
    const text = accountEmptyText(0, 2)
    expect(text).toContain('筛选')
    expect(text).toContain('本身是有的')
    // 不允许退化成"暂无数据"
    expect(text).not.toBe('暂无数据')
  })

  it('真的没有数据时引导去新建，而不是让人反复翻筛选', () => {
    const text = accountEmptyText(0, 0)
    expect(text).toContain('新建账号')
    expect(text).not.toContain('清空筛选')
  })
})

describe('数据域与权限点选项', () => {
  it('数据域按权限从大到小排列（scopeWithin 依赖此顺序）', () => {
    expect(DATA_SCOPE_OPTIONS.map((item) => item.value)).toEqual([
      'PLATFORM',
      'SERVICE_PROVIDER',
      'MERCHANT',
      'DIRECT_MERCHANT'
    ])
  })

  it('权限点按组给出，且组内非空', () => {
    expect(PERMISSION_GROUPS.length).toBeGreaterThan(0)
    for (const group of PERMISSION_GROUPS) {
      expect(group.codes.length).toBeGreaterThan(0)
      // 权限点必须带域前缀，避免出现 'read' 这类无法判归属的裸码
      for (const code of group.codes) {
        expect(code).toMatch(/^[a-z][a-z0-9_]*\.[a-z]/)
      }
    }
  })

  it('账号列含操作列，且 actionColumnKey 默认为 actions', () => {
    expect(ACCOUNT_COLUMNS.some((column) => column.key === 'actions')).toBe(true)
  })
})

describe('一次性密码文案', () => {
  it('必须同时说明"只显示一次"与"勿用聊天工具明文发送"', () => {
    // 这两句是这段文案存在的全部理由，任一缺失都会导致密码被粘进聊天窗口
    expect(ONE_TIME_PASSWORD_NOTICE).toContain('只显示这一次')
    expect(ONE_TIME_PASSWORD_NOTICE).toContain('请勿通过聊天工具明文发送')
    expect(ONE_TIME_PASSWORD_NOTICE).toContain('无法再次查看')
  })
})
