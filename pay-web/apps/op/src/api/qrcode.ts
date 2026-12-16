import type { QueryParams } from '@pos-web/request'
import { http } from './instance'

/**
 * 收款码（固定码 / 动态码）。
 *
 * 线下收单入口：固定码贴收银台（金额顾客输入），动态码按单生成（金额由订单决定）。
 * 每个码必须绑定号源 —— 扫这个码的每一笔钱都走那个号源的额度与费率。
 *
 * 显示走字典：`qrcodeType`（FIXED/DYNAMIC）、`qrcodeStatus`（ACTIVE/DISABLED/...）。
 */

export interface QrcodeView {
  readonly code_no: string
  readonly qrcode_type: string
  readonly mch_no: string
  readonly mch_name: string
  readonly store_name: string
  readonly source_no: string
  readonly status: string
  readonly created_at: string
}

export interface QrcodeCreatePayload {
  qrcode_type: string
  mch_no: string
  mch_name?: string
  store_name?: string
  source_no: string
}

export interface QrcodeBatchPayload {
  qrcode_type: string
  count: number
  mch_no: string
  mch_name?: string
  store_name?: string
  source_no: string
}

export function fetchQrcodes(query: QueryParams): Promise<QrcodeView[]> {
  return http.get<QrcodeView[]>('/v1/admin/qrcode/list', query)
}

export function createQrcode(payload: QrcodeCreatePayload, idempotencyKey: string): Promise<QrcodeView> {
  return http.post<QrcodeView>('/v1/admin/qrcode/create', payload, { idempotencyKey })
}

export function batchCreateQrcodes(
  payload: QrcodeBatchPayload,
  idempotencyKey: string
): Promise<{ readonly created: readonly QrcodeView[] }> {
  return http.post<{ created: QrcodeView[] }>('/v1/admin/qrcode/batch', payload, { idempotencyKey })
}

export function setQrcodeStatus(
  codeNo: string,
  status: 'ACTIVE' | 'DISABLED',
  idempotencyKey: string
): Promise<QrcodeView> {
  return http.post<QrcodeView>('/v1/admin/qrcode/status', { code_no: codeNo, status }, { idempotencyKey })
}

export function downloadQrcodes(
  codeNos: readonly string[],
  idempotencyKey: string
): Promise<{ readonly file_name: string; readonly count: number }> {
  return http.post<{ file_name: string; count: number }>(
    '/v1/admin/qrcode/download',
    { code_nos: codeNos },
    { idempotencyKey }
  )
}
