import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { checkOwnerSentinel } from '../dm-admin'
import { DIRECT_MERCHANTS } from './seed'

/**
 * 直连商户写操作 fixtures（需求 §7.1）。
 *
 * 只模拟后端**真实存在**的端点：create / update / status / close。
 * 后端没有 dm/sign、dm/settle-config、dm/capability、dm/init-admin、
 * dm/recover、dm/deactivate-readiness——按 L3515 这些路由已移除，
 * 不再给不存在的 UI 提供"看起来能用"的假后端。
 *
 * 三条硬规则的拦截都放在这里（扮演后端），而不是只在前端禁用按钮：
 * 1. 归属标识非 0 → 建档直接拒；
 * 2. 建档即四合一，前端不得伪造后续步骤成功；
 * 3. dm/status 只开作业单（DRAFT），审批通过才改状态；停用前必须关合单。
 *
 * 列表与写操作共用同一份可变状态，避免"建档成功但列表看不到"的假象。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

interface DmRecord {
  mch_no: string
  tenant_id: string
  mch_name: string
  status: string
  signed: boolean
  settle_configured: boolean
  combine_enabled: boolean
  in_transit_combine: number
  open_refund: number
  settle_mode: string
  channel_code: string
  created_at: string
  /**
   * 渠道接入配置（一商户 × 多渠道 × 版本化字段）。
   *
   * 直连商户是"商户自己与渠道签约"，所以这套凭据**属于商户**，不属于平台。
   * 缺了它商户无法发起支付 —— 这是直连和间连最本质的差别
   * （间连用服务商的 AppID，商户侧不需要配）。
   *
   * 密钥只存掩码：明文密钥后端不落库、也不该回显给前端。
   */
  channel_configs: DmChannelConfigItem[]
}

/** 直连商户某个渠道的接入配置。 */
export interface DmChannelConfigItem {
  channel_code: string
  config_version: string
  /** 渠道专属配置；密钥字段为掩码（`sk_****末4位`）。 */
  config: Record<string, string>
  ready: boolean
  updated_at: string
}

const DMS = new Map<string, DmRecord>()
let seq = 100

/** 种子侧的直连商户落到可变状态：列表与写操作共用同一份，避免两份事实。 */
for (const row of DIRECT_MERCHANTS) {
  DMS.set(row.mch_no, {
    mch_no: row.mch_no,
    tenant_id: row.tenant_id,
    mch_name: row.mch_name,
    status: row.status,
    signed: row.sign_status === 'SIGNED',
    // 种子无独立结算状态位：已签约且已开通的种子行视为已完成独立结算配置。
    settle_configured: row.sign_status === 'SIGNED' && row.status === 'ACTIVE',
    combine_enabled: row.combine_pay_enabled === 1,
    in_transit_combine: 0,
    open_refund: 0,
    settle_mode: row.settle_mode,
    channel_code: row.channel_code,
    created_at: row.created_at,
    channel_configs: seedConfig(row.mch_no, row.channel_code, row.sign_status === 'SIGNED')
  })
}

/**
 * 造一份稳定的种子渠道配置。
 *
 * 用商户号末四位做 AppID 后缀而不是随机值 —— fixture 要可复现：
 * 同一份种子每次跑出的 AppID 必须一致，否则截图比对和快照测试会飘。
 *
 * 已签约的商户给"配置完整"，未签约的给"缺密钥"，
 * 这样页面上能同时看到 `ready=true/false` 两种状态，不用造数据才能验。
 */
function seedConfig(mchNo: string, channelCode: string, signed: boolean): DmChannelConfigItem[] {
  const tail = mchNo.slice(-4)
  const secretMask = signed ? `sk_****${tail}` : ''
  const base: Record<string, Record<string, string>> = {
    WXPAY: {
      mchid: `1900${tail}`,
      appid: `wx${mchNo}0001`.slice(0, 18),
      api_v3_key: secretMask,
      serial_no: `5F3A9C2E${tail}`,
      private_key: secretMask,
      notify_url: `https://pay.example.com/notify/wxpay/${mchNo}`
    },
    ALIPAY: {
      app_id: `2021${tail}0001`,
      private_key: secretMask,
      alipay_public_key: 'MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8A',
      gateway_url: 'https://openapi.alipay.com/gateway.do',
      notify_url: `https://pay.example.com/notify/alipay/${mchNo}`
    },
    UNIONPAY: {
      mer_id: `8981${tail}0001`,
      sign_cert: 'MIIK…签名证书',
      sign_cert_pwd: secretMask,
      notify_url: `https://pay.example.com/notify/unionpay/${mchNo}`
    },
    DCEP: {
      mer_id: `1000${tail}0001`,
      operator: '工商银行',
      api_key: secretMask,
      notify_url: `https://pay.example.com/notify/dcep/${mchNo}`
    }
  }
  const version: Record<string, string> = {
    WXPAY: 'V3',
    ALIPAY: 'RSA2',
    UNIONPAY: '5.1.0',
    DCEP: 'V1'
  }
  if (!signed) return []
  const config = base[channelCode]
  if (!config) return []
  const hasPlain = Object.entries(config).some(([key, value]) => !isSecretKey(key) && value)
  const hasSecret = Object.entries(config).some(([key, value]) => isSecretKey(key) && value)
  return [
    {
      channel_code: channelCode,
      config_version: version[channelCode] ?? 'V1',
      config,
      ready: hasPlain && hasSecret,
      updated_at: '2026-12-08 10:00:00'
    }
  ]
}

function isSecretKey(key: string): boolean {
  const lower = key.toLowerCase()
  return (
    lower.includes('secret') ||
    lower.includes('private_key') ||
    lower.includes('password') ||
    lower.includes('pwd') ||
    lower.endsWith('_key')
  )
}

function maskSecret(value: string): string {
  const trimmed = value.trim()
  if (!trimmed) return ''
  if (trimmed.length <= 4) return 'sk_****'
  return `sk_****${trimmed.slice(-4)}`
}

/** 预置一条"未签约"的停留态，便于验证硬规则 2。 */
DMS.set('DM20260001', {
  mch_no: 'DM20260001',
  tenant_id: 't601',
  mch_name: '示例直连商户（待签约）',
  status: 'PENDING_SIGN',
  signed: false,
  settle_configured: false,
  combine_enabled: false,
  in_transit_combine: 0,
  open_refund: 0,
  settle_mode: 'T1',
  channel_code: 'WXPAY',
  created_at: '2026-11-30',
  // 未签约 → 凭据不完整（没密钥），`ready=false`
  channel_configs: seedConfig('DM20260001', 'WXPAY', false)
})

/** 预置"合单已开 + 在途 3 笔 + 未结退款 1 笔"：用于验证后端 dm/status 的合单闸门。 */
DMS.set('DM20260002', {
  mch_no: 'DM20260002',
  tenant_id: 't602',
  mch_name: '示例直连商户（合单未关，停用会被拒）',
  status: 'ACTIVE',
  signed: true,
  settle_configured: true,
  combine_enabled: true,
  in_transit_combine: 3,
  open_refund: 1,
  settle_mode: 'T1',
  channel_code: 'UNIONPAY',
  created_at: '2026-10-12',
  channel_configs: seedConfig('DM20260002', 'UNIONPAY', true)
})

/** 列表/详情对外行形状：`combine_pay_enabled` 用 0/1，与契约和列表列一致。 */
export interface DmListRow {
  readonly tenant_id: string
  readonly mch_no: string
  readonly mch_name: string
  readonly status: string
  readonly settle_mode: string
  readonly channel_code: string
  readonly combine_pay_enabled: number
  readonly signed: boolean
  readonly settle_configured: boolean
  readonly created_at: string
}

/**
 * 列表/详情接口用的行投影。
 *
 * 内部状态用 `combine_enabled: boolean`（判断方便），对外必须给
 * `combine_pay_enabled: 0 | 1`——列表现有列与契约都用后者。
 */
export function dmRecords(): readonly DmListRow[] {
  return [...DMS.values()].map((row) => ({
    tenant_id: row.tenant_id,
    mch_no: row.mch_no,
    mch_name: row.mch_name,
    status: row.status,
    settle_mode: row.settle_mode,
    channel_code: row.channel_code,
    combine_pay_enabled: row.combine_enabled ? 1 : 0,
    signed: row.signed,
    settle_configured: row.settle_configured,
    created_at: row.created_at
  }))
}

function ensure(mchNo: string): DmRecord | null {
  return DMS.get(mchNo) ?? null
}

export const dmAdminFixtureRoutes: readonly FixtureRoute[] = [
  // ① 建档（后端四合一：建档 + 签约 + 结算 + 能力）
  {
    method: 'POST',
    path: '/v1/admin/dm/create',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      if (!body['mch_name']) return rejected('主体名称必填')
      if (!body['license_no']) return rejected('统一社会信用代码必填')
      if (!body['legal_name']) return rejected('法人姓名必填')
      if (!body['category_code']) return rejected('经营类目必填')
      if (!body['settle_account_name'] || !body['settle_account_mask']) {
        return rejected('结算账户必填，且须先完成验真')
      }
      /*
       * 归属标识硬规则：**缺省与非法值同等对待**。
       * 语义是"服务端断言它恒为 0"，不是"必须传 0"——缺省视为未申报，等同非法值。
       * 空串单独挡：`Number('') === 0`，只做数值比较会把"没填"误判成合法 0。
       */
      const sentinel = 'owner_sp_no' in body ? body['owner_sp_no'] : undefined
      const check = checkOwnerSentinel(sentinel)
      if (!check.ok) {
        return rejected(
          sentinel === undefined
            ? '建档被拒：请求缺少归属标识 owner_sp_no。直连必须显式申报为 0，服务端不替你默认。'
            : `建档被拒：${check.reason}`
        )
      }

      seq += 1
      const mchNo = `DM2026${String(seq).padStart(4, '0')}`
      const row: DmRecord = {
        mch_no: mchNo,
        tenant_id: `t${seq}`,
        mch_name: String(body['mch_name']),
        // 建档完成 = 待签约，不是已开通。
        status: 'PENDING_SIGN',
        signed: false,
        settle_configured: false,
        combine_enabled: false,
        in_transit_combine: 0,
        open_refund: 0,
        settle_mode: 'T1',
        channel_code: String(body['channel_code'] ?? 'WXPAY'),
        created_at: new Date().toISOString(),
        // 新建商户还没有渠道凭据：空列表，等功能页按渠道逐个添加
        channel_configs: []
      }
      DMS.set(mchNo, row)
      return ok({
        mch_no: mchNo,
        tenant_id: row.tenant_id,
        status: row.status,
        next_step: '建档已受理。渠道签约、独立结算与能力配置由后端建档流程处理；本端不提供单独的签约/结算/能力操作。'
      })
    }
  },

  // 编辑通用字段（路径对齐 DirectMerchantAdminController:90）
  {
    method: 'POST',
    path: '/v1/admin/dm/update',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const row = body?.['mch_no'] ? ensure(String(body['mch_no'])) : null
      if (!row) return rejected('直连商户不存在')
      if (body?.['mch_name']) {
        return rejected('主体信息只能平台审批后改，不允许在此直接修改')
      }
      return ok({ mch_no: row.mch_no, note: '通用字段已更新并留痕。' })
    }
  },

  // 停用/清退/注销作业单（路径与 body 对齐 DeactivationAdminController.OpenRequest）
  {
    method: 'POST',
    path: '/v1/admin/dm/status',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      if (body['subject_type'] !== 'DM') return rejected('直连停用 subject_type 必须为 DM')
      const type = String(body['deactivate_type'] ?? '').toUpperCase()
      if (!['SUSPEND', 'CLEAR', 'CANCEL'].includes(type)) {
        return rejected('停用类型只能是 SUSPEND / CLEAR / CANCEL')
      }
      if (!body['tenant_id']) return rejected('租户号必填')
      const row = body['subject_no'] ? ensure(String(body['subject_no'])) : null
      if (!row) return rejected('直连商户不存在')
      if (body['tenant_id'] !== row.tenant_id) return rejected('租户与主体不匹配')
      if (!body['reason_code'] || String(body['reason_code']).trim() === '') {
        return rejected('停用原因码必填')
      }
      if (!body['reason'] || String(body['reason']).trim().length < 5) {
        return rejected('停用原因至少 5 个字（审批依据）')
      }
      // 后端 doOpen 对 DM 强制校验合单已关；在途与未结退款同样逐条列出，便于运营一次看清。
      const blockers: string[] = []
      if (row.combine_enabled) blockers.push('合单能力仍开启，必须先在能力配置里关闭')
      if (row.in_transit_combine > 0) blockers.push(`在途合单 ${row.in_transit_combine} 笔未处理`)
      if (row.open_refund > 0) blockers.push(`未结退款 ${row.open_refund} 笔未处理`)
      if (blockers.length > 0) return rejected(`停用被拒：${blockers.join('；')}`)
      // dm/status 只开作业单，不直接改状态；审批通过才执行。
      return ok({
        op_no: `DO${row.mch_no}`,
        subject_type: 'DM',
        deactivate_type: type,
        tenant_id: row.tenant_id,
        subject_no: row.mch_no,
        status: 'DRAFT',
        stage: 1,
        note: '停用作业单已发起（DRAFT）：审批通过才改主体状态。退款、对账、查询、结算四项仍可用。'
      })
    }
  },

  // 注销前置校验（后端 DirectMerchantAdminController:136）
  // 真实契约：query 两参 tenant_id / mch_no，返回 DirectView，只校验不改状态。
  // 真正的状态变更由 /v1/admin/dm/status 的 CANCEL 作业单完成（见上方路由）。
  {
    method: 'POST',
    path: '/v1/admin/dm/close',
    handler: (request) => {
      const tenantId = request.query.get('tenant_id')
      const mchNo = request.query.get('mch_no')
      if (!tenantId || !mchNo) return rejected('tenant_id 与 mch_no 为必填 query 参数')
      const row = ensure(mchNo)
      if (!row) return rejected('直连商户不存在')
      if (tenantId !== row.tenant_id) return rejected('租户与主体不匹配')
      // 后端 close() 只校验 combinePayEnabled，返回 DirectView；六道闸门由 /dm/status 作业单把关。
      if (row.combine_enabled) {
        return rejected('停用/注销直连商户前必须关闭合单能力并处理在途合单')
      }
      const view = dmRecords().find((item) => item.mch_no === mchNo)
      return ok(view)
    }
  },

  // ── 渠道接入配置（按渠道多套 + 版本化字段）────────────────────
  /*
   * 凭据含密钥，读取要单独授权（channel.secret.read）；
   * 一个直连商户可配置多个渠道，每个渠道字段集合由渠道本身决定。
   */
  {
    method: 'GET',
    path: '/v1/admin/dm/channel-config',
    handler: (request) => {
      const mchNo = request.query.get('mch_no')
      if (!mchNo) return rejected('mch_no 为必填 query 参数')
      const row = ensure(mchNo)
      if (!row) return rejected('直连商户不存在')
      return ok({ mch_no: row.mch_no, configs: row.channel_configs })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/dm/channel-config',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      const mchNo = String(body['mch_no'] ?? '')
      const row = ensure(mchNo)
      if (!row) return rejected('直连商户不存在')
      const channelCode = String(body['channel_code'] ?? '').trim().toUpperCase()
      if (!['WXPAY', 'ALIPAY', 'UNIONPAY', 'DCEP', 'OTHER'].includes(channelCode)) {
        return rejected('channel_code 仅支持 WXPAY / ALIPAY / UNIONPAY / DCEP / OTHER')
      }
      const configVersion = String(body['config_version'] ?? '').trim()
      if (!configVersion) return rejected('config_version 为必填参数')
      const rawConfig = body['config']
      if (!rawConfig || typeof rawConfig !== 'object') return rejected('config 不能为空')
      const incoming: Record<string, string> = {}
      for (const [key, value] of Object.entries(rawConfig as Record<string, unknown>)) {
        if (!/^[a-z][a-z0-9_]{0,39}$/.test(key)) return rejected(`非法的配置字段名：${key}`)
        incoming[key] = String(value ?? '').trim()
      }
      for (const [key, value] of Object.entries(incoming)) {
        if (key.includes('notify') && value && !/^https:\/\//.test(value)) {
          return rejected('回调地址必须以 https:// 开头')
        }
      }
      const existing = row.channel_configs.find((item) => item.channel_code === channelCode)
      const merged: Record<string, string> = { ...incoming }
      for (const [key, value] of Object.entries(incoming)) {
        if (isSecretKey(key) && !value && existing?.config[key]) {
          merged[key] = existing.config[key]
        }
      }
      const hasPlain = Object.entries(merged).some(([key, value]) => !isSecretKey(key) && value)
      const hasSecret = Object.entries(merged).some(([key, value]) => isSecretKey(key) && value)
      const masked: Record<string, string> = {}
      for (const [key, value] of Object.entries(merged)) {
        masked[key] = isSecretKey(key) ? maskSecret(value) : value
      }
      const item: DmChannelConfigItem = {
        channel_code: channelCode,
        config_version: configVersion,
        config: masked,
        ready: hasPlain && hasSecret,
        updated_at: new Date().toISOString().slice(0, 19).replace('T', ' ')
      }
      row.channel_configs = [
        ...row.channel_configs.filter((cfg) => cfg.channel_code !== channelCode),
        item
      ].sort((a, b) => a.channel_code.localeCompare(b.channel_code))
      return ok({ mch_no: row.mch_no, configs: row.channel_configs })
    }
  },
  {
    method: 'DELETE',
    path: '/v1/admin/dm/channel-config',
    handler: (request) => {
      const mchNo = request.query.get('mch_no')
      const channelCode = request.query.get('channel_code')
      if (!mchNo || !channelCode) return rejected('mch_no 与 channel_code 为必填 query 参数')
      const row = ensure(mchNo)
      if (!row) return rejected('直连商户不存在')
      row.channel_configs = row.channel_configs.filter(
        (item) => item.channel_code !== channelCode.toUpperCase()
      )
      return ok(true)
    }
  }
]