/**
 * @pos-web/request 唯一出口。
 *
 * 约束：只依赖 shared 与 axios；不认 store、不读 Cookie、不注入令牌、不产生 UI 副作用。
 */

/** 接口统一前缀；族前缀由后端 pay-access 登记，前端不得自造（F11 §6.1）。 */
export const API_PREFIX = '/v1'

/** 每次请求必须携带的排障 ID 请求头（F10 §4.1）。 */
export const REQUEST_ID_HEADER = 'X-Request-Id'

/** 写操作幂等键请求头（F10 §6）。 */
export const IDEMPOTENCY_KEY_HEADER = 'Idempotency-Key'

export { ApiError } from './api-error'
export type { ApiErrorInit, ApiErrorKind } from './api-error'
export { createHttpClient } from './client'
export type {
  HttpClient,
  HttpClientOptions,
  PageResult,
  QueryParams,
  RequestOptions,
  SessionHandlers
} from './client'
export { createFixtureAdapter, matchEnum, matchKeyword, pageOf } from './fixture-adapter'
export type {
  FixtureAdapterOptions,
  FixtureHandler,
  FixtureRequest,
  FixtureResult,
  FixtureRoute
} from './fixture-adapter'
