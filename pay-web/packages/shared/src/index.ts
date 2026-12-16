/**
 * @pos-web/shared 唯一出口。
 *
 * 本包只放纯函数与常量：不得 import vue / antdv-next / axios，不得访问 DOM 或网络。
 * 业务口径在此集中维护，页面与组件不得各自复制常量。
 */

/** 四类数据域，取值与后端令牌一致（F10 §1.3）。 */
export type DataScope = 'PLATFORM' | 'SERVICE_PROVIDER' | 'MERCHANT' | 'DIRECT_MERCHANT'

/** 四个登录入口，`entry` 只是令牌上的入口声明，不构成权限（F10 §1.3）。 */
export type ConsoleEntry = 'MGMT' | 'PARTNER' | 'MCH' | 'DM'

export * from './envelope'
export * from './money'
export * from './datetime'
export * from './status'
export * from './dict'
export * from './error-code'
export * from './mask'
export * from './idempotency'
export * from './validation'
export * from './permission'
export * from './trial'
