/**
 * 错误码解析（02/13 §1）。
 *
 * 编码为 8 位四段：[域 2][类型 1][可重试 1][序号 4]。
 * 前端只解析类型位与可重试位，不复制完整 82 码文案表（文案以 02/13 为唯一源）。
 */

import type { ErrorAction } from './envelope'

export interface ErrorCodeParts {
  readonly domain: '10' | '20' | '30' | '40' | '50' | '60' | '70' | '80' | string
  /** 1 参数错 / 2 业务规则拒 / 3 权限拒 / 4 上游错 / 5 系统错 */
  readonly type: '1' | '2' | '3' | '4' | '5' | string
  /** 0 不可重试 / 1 可重试 / 2 需人工 */
  readonly retryable: '0' | '1' | '2' | string
  readonly serial: string
}

const EIGHT_DIGITS = /^(\d{2})(\d)(\d)(\d{4})$/

export function parseErrorCode(code: string | null | undefined): ErrorCodeParts | null {
  const matched = EIGHT_DIGITS.exec(code ?? '')
  if (!matched) {
    return null
  }
  return {
    domain: matched[1] ?? '',
    type: matched[2] ?? '',
    retryable: matched[3] ?? '',
    serial: matched[4] ?? ''
  }
}

/** 令牌已失效（改密/停用/降权），唯一允许触发刷新单飞的码（F10 §4.1 #4）。 */
export const CODE_TOKEN_EXPIRED = '70300005'
export const CODE_TOKEN_MISSING = '70300004'
export const CODE_FORBIDDEN = '70300001'
export const CODE_NOT_FOUND_SAME_SHAPE = '70300002'
export const CODE_READONLY = '70300009'

/** 前端必须按 action 分支的少量关键码；其余按信封 action 使用。 */
const ACTION_BY_CODE: Readonly<Record<string, ErrorAction>> = {
  '70300001': 'NONE',
  '70300002': 'NONE',
  '70300003': 'NONE',
  '70300004': 'NONE',
  '70300005': 'NONE',
  '70300006': 'NONE',
  '70300007': 'NONE',
  '70300008': 'NONE',
  '70300009': 'NONE',
  '70300010': 'NONE',
  // 02/13 §2：业务/上游关键码，前端据此提示换支付方式或重试。
  '10200001': 'CONTACT_SUPPORT',
  '10200002': 'CONTACT_SUPPORT',
  '10200003': 'SWITCH_PAYMENT_METHOD',
  '10200004': 'CONTACT_SUPPORT',
  '10200005': 'RETRY',
  '10200006': 'CONTACT_SUPPORT',
  '10200007': 'CONTACT_SUPPORT',
  '10200011': 'CONTACT_SUPPORT',
  '10200012': 'CONTACT_SUPPORT',
  '10400001': 'RETRY',
  '10400002': 'RETRY',
  '10400003': 'RETRY',
  '10400004': 'SWITCH_PAYMENT_METHOD',
  '10500001': 'CONTACT_SUPPORT',
  '10500002': 'CONTACT_SUPPORT',
  '10500003': 'RETRY',
  '20200005': 'RETRY',
  '20400001': 'RETRY',
  '20400002': 'RETRY',
  '40200001': 'RETRY',
  '50200004': 'RETRY',
  '50200006': 'RETRY',
  '60200001': 'RETRY',
  '80500001': 'RETRY',
  '80500002': 'RETRY',
  '80500003': 'RETRY',
  '80500004': 'CONTACT_SUPPORT',
  '80500005': 'RETRY'
}

export function actionForCode(code: string | null | undefined): ErrorAction {
  return ACTION_BY_CODE[code ?? ''] ?? 'NONE'
}

export function isTokenExpiredCode(code: string | null | undefined): boolean {
  return code === CODE_TOKEN_EXPIRED
}

/** 权限拒绝或横向同形 404 都必须按类型位 3 判断，不用 HTTP 403（F12 §4.3）。 */
export function isPermissionTypeCode(code: string | null | undefined): boolean {
  return parseErrorCode(code)?.type === '3'
}

// ---------------------------------------------------------------- 统一错误文案

/**
 * 把异常转成"可对账"的展示文案（全站统一口径）。
 *
 * 为什么必须带上 `request_id`：用户报"支付失败了"是查不到的，
 * 有 request_id 才能定位到那一次请求。网络层失败时 `requestId` 取不到，
 * 此时也必须**显式说明"未获取到"**，而不是留空——留空会让人以为后端没生成。
 *
 * 从 16 个页面各写一遍收敛到这里：文案长度、括号全半角、缺失时的措辞
 * 在各页面之间原本互有差异，用户会以为错误类型也不同。
 */
export function describeRequestError(
  caught: unknown,
  fallback = '服务暂时不可用'
): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId
      ? `${caught.message}（request_id：${requestId}）`
      : `${caught.message}（request_id：未获取到（网络层失败））`
  }
  return `${fallback}（request_id：未获取到（网络层失败））`
}
