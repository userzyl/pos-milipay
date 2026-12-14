import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/**
 * 组织架构 / 岗位 / 人员 / 角色数据范围接口（§3.9、§3.11、§5.6.3、§18.1）。
 *
 * 后端返回 snake_case Map；本文件只做类型收敛，不改变字段名——页面与后端保持同一口径，
 * 避免"页面驼峰、接口下划线"两套命名在排查时对不上。
 */
export type OrgMap = Record<string, unknown>

export interface DeptNode {
  readonly id: number
  readonly parent_id: number | null
  readonly name: string
  readonly leader: string | null
  readonly sort_no: number
  readonly status: string
  readonly user_count: number
  readonly children: readonly DeptNode[]
}

export interface PostRow {
  readonly id: number
  readonly post_code: string
  readonly post_name: string
  readonly sort_no: number
  readonly status: string
  readonly user_count: number
}

export interface OrgUserRow {
  readonly user_no: string
  readonly login_name: string
  readonly real_name: string | null
  readonly mobile_mask: string | null
  readonly dept_id: number | null
  readonly dept_name: string | null
  readonly data_scope: string
  readonly status: string
  readonly role_codes: string | null
  readonly post_codes: string | null
  readonly last_login_at: string | null
  readonly created_at: string | null
}

export interface DeptDraft {
  readonly id?: number
  readonly parent_id?: number | null
  readonly name: string
  readonly leader?: string | null
  readonly sort_no?: number
  readonly status?: string
}

export interface PostDraft {
  readonly id?: number
  readonly post_code: string
  readonly post_name: string
  readonly sort_no?: number
  readonly status?: string
}

export interface OrgUserDraft {
  readonly login_name: string
  readonly real_name?: string
  readonly mobile?: string
  readonly dept_id?: number | null
  readonly post_ids?: readonly number[]
  readonly role_codes?: readonly string[]
  readonly data_scope: string
}

export interface OrgUserEditDraft {
  readonly real_name?: string
  readonly dept_id?: number | null
  readonly data_scope: string
}

type Raw = Record<string, unknown>

function asRaw(value: unknown): Raw {
  return value !== null && typeof value === 'object' ? (value as Raw) : {}
}

function text(value: unknown): string {
  return typeof value === 'string' ? value : value == null ? '' : String(value)
}

function number(value: unknown): number {
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

function nullableNumber(value: unknown): number | null {
  if (value === null || value === undefined || value === '') return null
  const parsed = number(value)
  return Number.isFinite(parsed) ? parsed : null
}

function nullableText(value: unknown): string | null {
  const parsed = text(value)
  return parsed === '' ? null : parsed
}

function toDept(value: unknown): DeptNode {
  const row = asRaw(value)
  return {
    id: number(row['id']),
    parent_id: nullableNumber(row['parent_id']),
    name: text(row['name']),
    leader: nullableText(row['leader']),
    sort_no: number(row['sort_no']),
    status: text(row['status']) || 'ACTIVE',
    user_count: number(row['user_count']),
    children: Array.isArray(row['children']) ? row['children'].map(toDept) : []
  }
}

function toDeptList(value: unknown): DeptNode[] {
  const list = Array.isArray(value) ? value : asRaw(value)['list']
  return (Array.isArray(list) ? list : []).map(toDept)
}

function toPost(value: unknown): PostRow {
  const row = asRaw(value)
  return {
    id: number(row['id']),
    post_code: text(row['post_code']),
    post_name: text(row['post_name']),
    sort_no: number(row['sort_no']),
    status: text(row['status']) || 'ACTIVE',
    user_count: number(row['user_count'])
  }
}

function toUser(value: unknown): OrgUserRow {
  const row = asRaw(value)
  return {
    user_no: text(row['user_no']),
    login_name: text(row['login_name']),
    real_name: nullableText(row['real_name']),
    mobile_mask: nullableText(row['mobile_mask']),
    dept_id: nullableNumber(row['dept_id']),
    dept_name: nullableText(row['dept_name']),
    data_scope: text(row['data_scope']) || 'PLATFORM',
    status: text(row['status']) || 'ACTIVE',
    role_codes: nullableText(row['role_codes']),
    post_codes: nullableText(row['post_codes']),
    last_login_at: nullableText(row['last_login_at']),
    created_at: nullableText(row['created_at'])
  }
}

function tenantParams(tenantId: string): QueryParams {
  return tenantId && tenantId !== '' ? { tenant_id: tenantId } : {}
}

// ---------------- 部门 ----------------

export function fetchDeptTree(tenantId: string): Promise<DeptNode[]> {
  return http.get<unknown>('/v1/admin/org/depts/tree', tenantParams(tenantId)).then(toDeptList)
}

export function createDept(draft: DeptDraft, tenantId: string, idempotencyKey: string): Promise<OrgMap> {
  return http.post<OrgMap>('/v1/admin/org/depts/create', deptPayload(draft, tenantId), {
    idempotencyKey
  })
}

export function updateDept(draft: DeptDraft, tenantId: string, idempotencyKey: string): Promise<OrgMap> {
  return http.post<OrgMap>('/v1/admin/org/depts/update', deptPayload(draft, tenantId), {
    idempotencyKey
  })
}

export function setDeptStatus(
  id: number,
  status: string,
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/depts/status',
    { tenant_id: tenantId || undefined, id, status },
    { idempotencyKey }
  )
}

export function deleteDept(id: number, tenantId: string, idempotencyKey: string): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/depts/delete',
    { tenant_id: tenantId || undefined, id },
    { idempotencyKey }
  )
}

// ---------------- 岗位 ----------------

export function fetchPosts(
  tenantId: string,
  query: { keyword?: string; status?: string } = {}
): Promise<PostRow[]> {
  return http
    .get<unknown>('/v1/admin/org/posts', {
      ...tenantParams(tenantId),
      keyword: query.keyword || undefined,
      status: query.status || undefined
    })
    .then((data) => {
      const list = Array.isArray(data) ? data : asRaw(data)['list']
      return (Array.isArray(list) ? list : []).map(toPost)
    })
}

export function createPost(draft: PostDraft, tenantId: string, idempotencyKey: string): Promise<OrgMap> {
  return http.post<OrgMap>('/v1/admin/org/posts/create', postPayload(draft, tenantId), {
    idempotencyKey
  })
}

export function updatePost(draft: PostDraft, tenantId: string, idempotencyKey: string): Promise<OrgMap> {
  return http.post<OrgMap>('/v1/admin/org/posts/update', postPayload(draft, tenantId), {
    idempotencyKey
  })
}

export function setPostStatus(
  id: number,
  status: string,
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/posts/status',
    { tenant_id: tenantId || undefined, id, status },
    { idempotencyKey }
  )
}

// ---------------- 人员 ----------------

export function fetchOrgUsers(
  tenantId: string,
  query: QueryParams = {}
): Promise<PageResult<OrgUserRow>> {
  return http
    .getPage<unknown>('/v1/admin/org/users', { ...tenantParams(tenantId), ...query })
    .then((page) => ({
      ...page,
      list: page.list.map(toUser)
    }))
}

export function createOrgUser(
  draft: OrgUserDraft,
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/users/create',
    {
      tenant_id: tenantId || undefined,
      login_name: draft.login_name.trim(),
      real_name: draft.real_name?.trim() || undefined,
      mobile: draft.mobile?.trim() || undefined,
      dept_id: draft.dept_id ?? null,
      post_ids: draft.post_ids ?? [],
      role_codes: draft.role_codes ?? [],
      data_scope: draft.data_scope
    },
    { idempotencyKey }
  )
}

export function updateOrgUser(
  userNo: string,
  draft: OrgUserEditDraft,
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/users/update',
    {
      tenant_id: tenantId || undefined,
      user_no: userNo,
      real_name: draft.real_name?.trim() || undefined,
      dept_id: draft.dept_id ?? null,
      data_scope: draft.data_scope
    },
    { idempotencyKey }
  )
}

export function setOrgUserStatus(
  userNos: readonly string[],
  status: string,
  reason: string,
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/users/status',
    {
      tenant_id: tenantId || undefined,
      user_nos: [...userNos],
      status,
      reason,
      mobile_verified: status === 'ACTIVE',
      reviewer: status === 'ACTIVE' ? 'ADMIN' : undefined
    },
    { idempotencyKey }
  )
}

export function resetOrgUserPassword(
  userNo: string,
  reason: string,
  tenantId: string,
  idempotencyKey: string
): Promise<{ user_no: string; must_change_password: boolean; delivered: boolean }> {
  return http
    .post<unknown>(
      '/v1/admin/org/users/reset-password',
      { tenant_id: tenantId || undefined, user_no: userNo, reason },
      { idempotencyKey }
    )
    .then((data) => {
      const row = asRaw(data)
      return {
        user_no: text(row['userNo'] ?? row['user_no']) || userNo,
        must_change_password: row['mustChangePassword'] === true || row['must_change_password'] === true,
        delivered: row['delivered'] === true
      }
    })
}

export function assignOrgUserRoles(
  userNo: string,
  roleCodes: readonly string[],
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/users/roles',
    { tenant_id: tenantId || undefined, user_no: userNo, role_codes: [...roleCodes] },
    { idempotencyKey }
  )
}

export function assignOrgUserPosts(
  userNo: string,
  postIds: readonly number[],
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/users/posts',
    { tenant_id: tenantId || undefined, user_no: userNo, post_ids: [...postIds] },
    { idempotencyKey }
  )
}

export function setOrgUserDataScope(
  userNo: string,
  dataScope: string,
  tenantId: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/org/users/data-scope',
    { tenant_id: tenantId || undefined, user_no: userNo, data_scope: dataScope },
    { idempotencyKey }
  )
}

// ---------------- 角色数据范围 ----------------

export interface RoleDataScope {
  readonly role_code: string
  readonly role_name: string | null
  readonly scope_type: string | null
}

export function fetchRoleDataScope(tenantId: string, roleCode: string): Promise<RoleDataScope> {
  return http
    .get<unknown>('/v1/admin/govern/roles/data-scope', {
      ...tenantParams(tenantId),
      role_code: roleCode
    })
    .then((data) => {
      const row = asRaw(data)
      return {
        role_code: text(row['role_code']) || roleCode,
        role_name: nullableText(row['role_name']),
        scope_type: nullableText(row['scope_type'])
      }
    })
}

export function saveRoleDataScope(
  tenantId: string,
  roleCode: string,
  scopeType: string,
  idempotencyKey: string
): Promise<OrgMap> {
  return http.post<OrgMap>(
    '/v1/admin/govern/roles/data-scope',
    { tenant_id: tenantId || undefined, role_code: roleCode, scope_type: scopeType },
    { idempotencyKey }
  )
}

function deptPayload(draft: DeptDraft, tenantId: string): Record<string, unknown> {
  return {
    tenant_id: tenantId || undefined,
    id: draft.id,
    parent_id: draft.parent_id ?? null,
    name: draft.name.trim(),
    leader: draft.leader?.trim() || null,
    sort_no: draft.sort_no ?? 0,
    status: draft.status
  }
}

function postPayload(draft: PostDraft, tenantId: string): Record<string, unknown> {
  return {
    tenant_id: tenantId || undefined,
    id: draft.id,
    post_code: draft.post_code.trim(),
    post_name: draft.post_name.trim(),
    sort_no: draft.sort_no ?? 0,
    status: draft.status
  }
}
