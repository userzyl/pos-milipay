import type { FixtureResult, FixtureRoute } from '@pos-web/request'

/**
 * 收款码 fixtures（固定码 / 动态码 / 批量生成 / 下载 / 停用）。
 *
 * ## 为什么收款码要单独立一块
 *
 * 收款码是「线下收单」的入口。它和线上支付最大的不同是：
 *   - 码是**实体**（打印出来贴收银台），所以有"生成 → 打印 → 停用"的生命周期
 *   - 码要**绑定号源**：扫这个码的每一笔钱都走那个号源的额度与费率
 *   - 固定码与动态码的金额来源不同（顾客输入 vs 订单决定），混了就对不上账
 *
 * 写操作改的是同一份可变状态（`QRCODES`），避免"生成成功但列表看不到"。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

export interface QrcodeRow {
  readonly code_no: string
  /** FIXED（固定码）/ DYNAMIC（动态码）—— 显示走字典 `qrcodeType`。 */
  readonly qrcode_type: string
  readonly mch_no: string
  readonly mch_name: string
  readonly store_name: string
  /** 绑定号源：这笔钱走哪个号源的额度与费率。 */
  readonly source_no: string
  /** ACTIVE / DISABLED / EXPIRED / PENDING —— 显示走字典 `qrcodeStatus`。 */
  readonly status: string
  readonly created_at: string
}

const QRCODES = new Map<string, QrcodeRow>()
let seq = 100

/** 种子：6 条，含启用 / 停用 / 失效三种态，覆盖固定码与动态码。 */
const SEED: readonly QrcodeRow[] = [
  {
    code_no: 'QR2026120001',
    qrcode_type: 'FIXED',
    mch_no: 'M202600001',
    mch_name: '示例商户（总部）',
    store_name: '人民路旗舰店',
    source_no: 'S-WX-001',
    status: 'ACTIVE',
    created_at: '2026-11-20 10:12:00'
  },
  {
    code_no: 'QR2026120002',
    qrcode_type: 'FIXED',
    mch_no: 'M202600001',
    mch_name: '示例商户（总部）',
    store_name: '人民路旗舰店',
    source_no: 'S-WX-002',
    status: 'DISABLED',
    created_at: '2026-11-20 10:15:00'
  },
  {
    code_no: 'QR2026120003',
    qrcode_type: 'DYNAMIC',
    mch_no: 'M202600002',
    mch_name: '示例商户（分部）',
    store_name: '科技园店',
    source_no: 'S-ALI-001',
    status: 'ACTIVE',
    created_at: '2026-11-25 14:30:00'
  },
  {
    code_no: 'QR2026120004',
    qrcode_type: 'DYNAMIC',
    mch_no: 'M202600002',
    mch_name: '示例商户（分部）',
    store_name: '科技园店',
    source_no: 'S-ALI-001',
    status: 'EXPIRED',
    created_at: '2026-11-25 14:35:00'
  },
  {
    code_no: 'QR2026120005',
    qrcode_type: 'FIXED',
    mch_no: 'M202600003',
    mch_name: '示例商户（加盟）',
    store_name: '城南分店',
    source_no: 'S-WX-001',
    status: 'PENDING',
    created_at: '2026-12-01 09:05:00'
  },
  {
    code_no: 'QR2026120006',
    qrcode_type: 'FIXED',
    mch_no: 'M202600003',
    mch_name: '示例商户（加盟）',
    store_name: '城南分店',
    source_no: 'S-WX-002',
    status: 'ACTIVE',
    created_at: '2026-12-01 09:10:00'
  }
]
for (const row of SEED) QRCODES.set(row.code_no, { ...row })

export function qrcodeRows(): readonly QrcodeRow[] {
  return [...QRCODES.values()].sort((a, b) => b.created_at.localeCompare(a.created_at))
}

export const qrcodeFixtureRoutes: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/admin/qrcode/list',
    handler: (request) => {
      const keyword = (request.query.get('keyword') ?? '').trim().toLowerCase()
      const status = request.query.get('status')
      const type = request.query.get('qrcode_type')
      const rows = qrcodeRows().filter((row) => {
        if (status && row.status !== status) return false
        if (type && row.qrcode_type !== type) return false
        if (!keyword) return true
        return (
          row.code_no.toLowerCase().includes(keyword) ||
          row.mch_no.toLowerCase().includes(keyword) ||
          row.mch_name.toLowerCase().includes(keyword) ||
          row.store_name.toLowerCase().includes(keyword)
        )
      })
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/qrcode/create',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      const type = String(body['qrcode_type'] ?? '').trim()
      if (!['FIXED', 'DYNAMIC'].includes(type)) {
        return rejected('收款码类型只能是 FIXED（固定码）或 DYNAMIC（动态码）')
      }
      const mchNo = String(body['mch_no'] ?? '').trim()
      if (!mchNo) return rejected('必须选择商户：收款码要落到具体商户名下')
      const sourceNo = String(body['source_no'] ?? '').trim()
      if (!sourceNo) {
        return rejected('必须绑定号源：扫这个码的每一笔钱都走该号源的额度与费率')
      }

      /*
       * 同一商户 + 同一门店 + 同一号源 下不允许重复的固定码。
       * 固定码是贴出来的实体，重复生成会出现"两张贴纸指向同一个收银点"，
       * 对账时分不清顾客扫的是哪张。动态码不受限（按单生成）。
       */
      if (type === 'FIXED') {
        const storeName = String(body['store_name'] ?? '').trim()
        const dup = [...QRCODES.values()].find(
          (row) =>
            row.qrcode_type === 'FIXED' &&
            row.mch_no === mchNo &&
            row.store_name === storeName &&
            row.source_no === sourceNo &&
            row.status !== 'DISABLED'
        )
        if (dup) {
          return rejected(
            `该门店在该号源下已有启用中的固定码（${dup.code_no}）。如需重贴请先停用旧码。`
          )
        }
      }

      seq += 1
      const codeNo = `QR2026${String(seq).padStart(4, '0')}`
      /*
       * 新建的码是「待激活」（PENDING）：还没绑定好打印/展示，
       * 直接给 ACTIVE 会让运营以为已经能收款了。
       */
      const row: QrcodeRow = {
        code_no: codeNo,
        qrcode_type: type,
        mch_no: mchNo,
        mch_name: String(body['mch_name'] ?? ''),
        store_name: String(body['store_name'] ?? '').trim() || '未命名门店',
        source_no: sourceNo,
        status: 'PENDING',
        created_at: new Date().toISOString().slice(0, 19).replace('T', ' ')
      }
      QRCODES.set(codeNo, row)
      return ok(row)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/qrcode/batch',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const count = Number(body?.['count'] ?? 0)
      if (!Number.isSafeInteger(count) || count < 1) return rejected('批量生成数量必须是正整数')
      if (count > 200) return rejected('单次批量生成不超过 200 个（多了要先分批，便于核对）')
      const mchNo = String(body?.['mch_no'] ?? '').trim()
      if (!mchNo) return rejected('必须选择商户')
      const sourceNo = String(body?.['source_no'] ?? '').trim()
      if (!sourceNo) return rejected('必须绑定号源')

      const created: QrcodeRow[] = []
      const storeName = String(body?.['store_name'] ?? '').trim() || '未命名门店'
      for (let i = 0; i < count; i += 1) {
        seq += 1
        const codeNo = `QR2026${String(seq).padStart(4, '0')}`
        const row: QrcodeRow = {
          code_no: codeNo,
          qrcode_type: String(body?.['qrcode_type'] ?? 'FIXED'),
          mch_no: mchNo,
          mch_name: String(body?.['mch_name'] ?? ''),
          store_name: `${storeName} #${i + 1}`,
          source_no: sourceNo,
          status: 'PENDING',
          created_at: new Date().toISOString().slice(0, 19).replace('T', ' ')
        }
        QRCODES.set(codeNo, row)
        created.push(row)
      }
      return ok({ created })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/qrcode/status',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const codeNo = String(body?.['code_no'] ?? '').trim()
      const row = QRCODES.get(codeNo)
      if (!row) return rejected('收款码不存在')
      const next = String(body?.['status'] ?? '')
      if (!['ACTIVE', 'DISABLED'].includes(next)) {
        return rejected('收款码状态只能在启用与停用之间切换')
      }
      // 已失效的动态码不能直接启回来——它已经过期，只能重新生成
      if (row.status === 'EXPIRED' && next === 'ACTIVE') {
        return rejected('已失效的动态码不能重新启用，请重新生成')
      }
      QRCODES.set(codeNo, { ...row, status: next })
      return ok(QRCODES.get(codeNo))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/qrcode/download',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const codes = Array.isArray(body?.['code_nos']) ? (body['code_nos'] as unknown[]) : []
      if (codes.length === 0) return rejected('请选择要下载的收款码')
      const found = codes.map((c) => QRCODES.get(String(c))).filter(Boolean)
      if (found.length !== codes.length) return rejected('部分收款码不存在，请刷新列表后重试')
      /*
       * 返回"下载批次"而不是图片二进制：真实环境是异步打包（zip）后给下载链接。
       * 这里给一个带文件名的下载任务，前端展示"已生成，可下载"。
       */
      return ok({
        file_name: `qrcode-${codes.length}-${Date.now()}.zip`,
        count: found.length
      })
    }
  }
]
