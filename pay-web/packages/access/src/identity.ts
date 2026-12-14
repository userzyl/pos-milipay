import type { ConsoleEntry, DataScope } from '@pos-web/shared'

/** `/me` 的账号对象（后端 snake_case，account 为 {id,name}）。 */
export interface MeAccount {
  readonly id: string
  readonly name: string
}

/** `/v1/account/me` 的 data 结构（F15 G2 未定稿前按当前实现）。 */
export interface MeData {
  readonly account: MeAccount | string
  readonly tenant: string
  readonly roles: readonly string[]
  readonly permissions: readonly string[]
  readonly data_scope: string
  readonly entry: string
  readonly readonly: boolean
}

/**
 * 登录/刷新响应（LoginResponse，Jackson SNAKE_CASE 后字段如下）。
 * tenant_code 仅登录返回；refresh 实测返回 null（18080 四端验证）。
 */
export interface LoginData {
  readonly account_id: string
  readonly tenant_id: string
  readonly tenant_code: string | null
  readonly entry: string
  readonly roles: readonly string[]
  readonly permissions: readonly string[]
  readonly data_scope: string
  readonly readonly: boolean
  readonly pwd_must_change: boolean
}

/** 前端会话身份：权限/数据域只来自服务端响应。 */
export interface ConsoleIdentity {
  readonly accountId: string
  readonly accountName: string
  readonly tenantId: string
  readonly entry: ConsoleEntry
  readonly dataScope: DataScope
  readonly roles: readonly string[]
  readonly permissions: readonly string[]
  readonly readonly: boolean
}

const DATA_SCOPES: readonly DataScope[] = [
  'PLATFORM',
  'SERVICE_PROVIDER',
  'MERCHANT',
  'DIRECT_MERCHANT'
]

const ENTRIES: readonly ConsoleEntry[] = ['MGMT', 'PARTNER', 'MCH', 'DM']

export function isDataScope(value: string): value is DataScope {
  return (DATA_SCOPES as readonly string[]).includes(value)
}

export function isConsoleEntry(value: string): value is ConsoleEntry {
  return (ENTRIES as readonly string[]).includes(value)
}

/**
 * `/me` → 内部身份。数据域或入口不在登记集合内时直接拒绝，
 * 不允许“未知按最大权限”或“默认放行”（06 §3.1）。
 */
export function mapMe(data: MeData): ConsoleIdentity {
  if (!isDataScope(data.data_scope)) {
    throw new Error(`未知数据域：${data.data_scope}`)
  }
  if (!isConsoleEntry(data.entry)) {
    throw new Error(`未知入口：${data.entry}`)
  }
  if (typeof data.tenant !== 'string' || !data.tenant) {
    throw new Error('会话缺少租户声明')
  }
  let accountId: string
  let accountName: string
  if (typeof data.account === 'string' && data.account) {
    accountId = data.account
    accountName = data.account
  } else if (
    data.account &&
    typeof data.account === 'object' &&
    typeof data.account.id === 'string' &&
    data.account.id
  ) {
    accountId = data.account.id
    accountName = data.account.name || data.account.id
  } else {
    throw new Error('会话缺少账号声明')
  }
  return {
    accountId,
    accountName,
    tenantId: data.tenant,
    entry: data.entry,
    dataScope: data.data_scope,
    roles: Array.isArray(data.roles) ? data.roles : [],
    permissions: Array.isArray(data.permissions) ? data.permissions : [],
    readonly: data.readonly === true
  }
}

/** 登录/刷新响应 → 内部身份。 */
export function mapLogin(data: LoginData, entryFallback: ConsoleEntry): ConsoleIdentity {
  if (!isDataScope(data.data_scope)) {
    throw new Error(`未知数据域：${data.data_scope}`)
  }
  const entry = isConsoleEntry(data.entry) ? data.entry : entryFallback
  return {
    accountId: data.account_id,
    accountName: data.account_id,
    tenantId: data.tenant_id,
    entry,
    dataScope: data.data_scope,
    roles: data.roles,
    permissions: data.permissions,
    readonly: data.readonly === true
  }
}
