import { computed, ref } from 'vue'
import { defineStore, type Pinia } from 'pinia'
import {
  CODE_TOKEN_EXPIRED,
  CODE_TOKEN_MISSING,
  type ConsoleEntry,
  type DataScope
} from '@pos-web/shared'
import type { HttpClient } from '@pos-web/request'
import { mapLogin, mapMe, type ConsoleIdentity, type LoginData, type MeData } from './identity'
import { createPermissionChecker, type PermissionChecker } from './permission'
import { visibleMenuSections, type ConsoleMenuSection, type VisibleMenuSection } from './menu'

export type SessionStatus = 'unknown' | 'anonymous' | 'authenticated' | 'error'

export interface LoginPayload {
  readonly tenant_code: string
  readonly account: string
  readonly password: string
  /** §3.11.5：平台岗 TOTP 动态码（6 位）。 */
  readonly mfa_code?: string
}

export interface ForgotSendPayload {
  readonly tenant_code: string
  readonly account: string
  readonly mobile: string
}

export interface ForgotSendResult {
  readonly masked_mobile: string
  readonly dev_code?: string
}

export interface ForgotConfirmPayload {
  readonly tenant_code: string
  readonly account: string
  readonly approver?: string
  readonly code: string
}

export interface ForgotConfirmResult {
  readonly request_no: string
  readonly token: string
  readonly expire_at?: string
}

export interface AuthStoreOptions {
  readonly entry: ConsoleEntry
  readonly http: HttpClient
}

export interface AuthStoreApi {
  readonly status: SessionStatus
  readonly identity: ConsoleIdentity | null
  readonly dataScope: DataScope | null
  readonly readonly: boolean
  readonly checker: PermissionChecker
  readonly pwdMustChange: boolean
  readonly errorMessage: string | null
  login(payload: LoginPayload): Promise<ConsoleIdentity>
  /** §3.11.5 找回密码三步。 */
  forgotSend(payload: ForgotSendPayload): Promise<ForgotSendResult>
  forgotConfirm(payload: ForgotConfirmPayload): Promise<ForgotConfirmResult>
  forgotReset(token: string, newPassword: string): Promise<void>
  ensureSession(options?: { force?: boolean }): Promise<ConsoleIdentity | null>
  refresh(): Promise<void>
  logout(): Promise<void>
  expire(): void
  consumeExpiredNotice(): boolean
  can(permission: string): boolean
  canAny(permissions: readonly string[]): boolean
  visibleMenus(sections: readonly ConsoleMenuSection[]): VisibleMenuSection[]
}

function isUnauthorized(caught: unknown): boolean {
  if (typeof caught !== 'object' || caught === null) return false
  const error = caught as { httpStatus?: unknown; code?: unknown }
  return (
    error.httpStatus === 401 ||
    error.code === CODE_TOKEN_MISSING ||
    error.code === CODE_TOKEN_EXPIRED
  )
}

export function createAuthStore(pinia: Pinia, options: AuthStoreOptions): AuthStoreApi {
  const useStore = defineStore(`pos-auth-${options.entry}`, () => {
    const status = ref<SessionStatus>('unknown')
    const identity = ref<ConsoleIdentity | null>(null)
    const pwdMustChange = ref(false)
    const errorMessage = ref<string | null>(null)
    const expiredNotice = ref(false)

    const checker = computed(() => createPermissionChecker(identity.value?.permissions ?? []))
    const dataScope = computed<DataScope | null>(() => identity.value?.dataScope ?? null)
    const readonly = computed(() => identity.value?.readonly === true)

    let ensurePromise: Promise<ConsoleIdentity | null> | null = null
    let refreshPromise: Promise<void> | null = null

    function apply(identityValue: ConsoleIdentity): void {
      identity.value = identityValue
      status.value = 'authenticated'
      errorMessage.value = null
    }

    function clear(nextStatus: SessionStatus): void {
      identity.value = null
      status.value = nextStatus
    }

    async function login(payload: LoginPayload): Promise<ConsoleIdentity> {
      const data = await options.http.post<LoginData>('/v1/auth/login', {
        tenant_code: payload.tenant_code,
        account: payload.account,
        password: payload.password,
        mfa_code: payload.mfa_code || undefined,
        entry: options.entry
      })
      const mapped = mapLogin(data, options.entry)
      pwdMustChange.value = data.pwd_must_change === true
      apply(mapped)
      return mapped
    }

    async function forgotSend(payload: ForgotSendPayload): Promise<ForgotSendResult> {
      return options.http.post<ForgotSendResult>('/v1/auth/forgot', {
        tenant_code: payload.tenant_code,
        account: payload.account,
        mobile: payload.mobile
      })
    }

    async function forgotConfirm(
      payload: ForgotConfirmPayload
    ): Promise<ForgotConfirmResult> {
      return options.http.post<ForgotConfirmResult>('/v1/auth/forgot/confirm', {
        tenant_code: payload.tenant_code,
        account: payload.account,
        approver: payload.approver || undefined,
        code: payload.code
      })
    }

    async function forgotReset(token: string, newPassword: string): Promise<void> {
      await options.http.post('/v1/auth/forgot/reset', {
        token,
        new_password: newPassword
      })
    }

    async function ensureSession(
      ensureOptions: { force?: boolean } = {}
    ): Promise<ConsoleIdentity | null> {
      if (!ensureOptions.force && status.value === 'authenticated' && identity.value) {
        return identity.value
      }
      if (ensurePromise) {
        return ensurePromise
      }
      ensurePromise = (async () => {
        try {
          const data = await options.http.get<MeData>('/v1/account/me')
          const mapped = mapMe(data)
          apply(mapped)
          return mapped
        } catch (caught) {
          if (isUnauthorized(caught)) {
            clear('anonymous')
            return null
          }
          clear('error')
          errorMessage.value = caught instanceof Error ? caught.message : '会话加载失败'
          throw caught
        } finally {
          ensurePromise = null
        }
      })()
      return ensurePromise
    }

    async function refresh(): Promise<void> {
      if (!refreshPromise) {
        refreshPromise = (async () => {
          const data = await options.http.post<LoginData>('/v1/auth/refresh')
          apply(mapLogin(data, options.entry))
        })().finally(() => {
          refreshPromise = null
        })
      }
      return refreshPromise
    }

    async function logout(): Promise<void> {
      try {
        await options.http.post('/v1/auth/logout')
      } catch {
        // 登出以服务端失效为准；即使请求失败也必须清理本地会话。
      } finally {
        clear('anonymous')
        pwdMustChange.value = false
      }
    }

    function expire(): void {
      clear('anonymous')
      expiredNotice.value = true
    }

    function consumeExpiredNotice(): boolean {
      const value = expiredNotice.value
      expiredNotice.value = false
      return value
    }

    return {
      status,
      identity,
      dataScope,
      readonly,
      checker,
      pwdMustChange,
      errorMessage,
      login,
      forgotSend,
      forgotConfirm,
      forgotReset,
      ensureSession,
      refresh,
      logout,
      expire,
      consumeExpiredNotice,
      can: (permission: string) => checker.value.can(permission),
      canAny: (permissions: readonly string[]) => checker.value.canAny(permissions),
      visibleMenus: (sections: readonly ConsoleMenuSection[]) =>
        visibleMenuSections(sections, checker.value, dataScope.value)
    }
  })

  return useStore(pinia)
}
