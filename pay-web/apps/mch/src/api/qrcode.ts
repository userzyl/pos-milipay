import { http } from './instance'

/**
 * 收款码（P-MC-13，需求 §4、§18.1）。
 *
 * 数据域：只返回本商户自己的码，不含渠道与号源信息。
 * `qr_no` 是固定码编号（`QR-FIX-<门店>` / `QR-TERM-<门店>-<终端>`），
 * 消费者扫的是这个码，因此**编号不可改**，换绑只能新建。
 */
export interface MchQrCode {
  readonly qr_no: string
  readonly qr_type: string
  readonly store_no: string
  readonly store_name: string
  readonly terminal_no: string | null
  readonly amount_mode: string
  readonly status: string
  readonly scan_count_30d: number
  readonly created_at: string
}

/** 收款码类型的中文与"钱怎么进来"的说明。 */
export const QR_TYPE_TEXT: Readonly<Record<string, { label: string; hint: string }>> = {
  STORE_FIXED: { label: '门店固定码', hint: '顾客扫这个码，金额由顾客输入' },
  TERMINAL: { label: '终端码', hint: '绑定到具体终端，用于指定收银台' }
}

/** 金额模式：固定码与输入金额是两种不同的收款体验，不可混用。 */
export const QR_AMOUNT_MODE_TEXT: Readonly<Record<string, string>> = {
  FIXED_OPEN: '顾客输入金额',
  INPUT_AMOUNT: '收银员输入金额'
}

/** GET /v1/mch/qrcodes（mch.qr.read）。 */
export function fetchMchQrCodes(params?: {
  readonly store_no?: string
}): Promise<MchQrCode[]> {
  return http.get<MchQrCode[]>('/v1/mch/qrcodes', params)
}

/** POST /v1/mch/qrcodes（mch.store.write）：固定码绑门店，动态码短有效期。 */
export function generateMchQrCode(
  payload: {
    readonly store_no?: string
    readonly terminal_no?: string
    readonly qr_type: 'FIXED' | 'DYNAMIC'
    readonly amount_mode?: 'FIXED_OPEN' | 'INPUT_AMOUNT'
  },
  idempotencyKey: string
): Promise<MchQrCode> {
  return http.post<MchQrCode>('/v1/mch/qrcodes', payload, { idempotencyKey })
}

/** POST /v1/mch/qrcodes/disable（mch.store.write）：停用即时生效。 */
export function disableMchQrCode(
  qrNo: string,
  idempotencyKey: string
): Promise<MchQrCode> {
  return http.post<MchQrCode>('/v1/mch/qrcodes/disable', { qr_no: qrNo }, { idempotencyKey })
}

/** 收款测试（接入自检，需求 08 §4.1）：证明"我现在能不能收到钱"。 */
export interface SelfCheckItem {
  readonly key: string
  readonly label: string
  readonly passed: boolean
  readonly detail: string
  readonly next_step: string | null
}

export interface SelfCheckResult {
  readonly passed: boolean
  readonly items: readonly SelfCheckItem[]
  readonly checked_at: string
  readonly request_id: string
}

/** POST /v1/mch/selfcheck（mch.app.read）。 */
export function runSelfCheck(): Promise<SelfCheckResult> {
  return http.post<SelfCheckResult>('/v1/mch/selfcheck')
}
