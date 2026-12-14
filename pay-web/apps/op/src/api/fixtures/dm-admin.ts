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
    created_at: row.created_at
  })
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
  created_at: '2026-11-30'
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
  created_at: '2026-10-12'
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
        created_at: new Date().toISOString()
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
  }
]
