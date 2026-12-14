import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { TRIAL_DAYS, trialRemainingDays } from '../sp-onboard'

/**
 * 服务商入驻 fixtures（需求 §5.1、§5.1.1）。
 *
 * 这一组把"前置三件"做成**真的会拦**的状态——不是前端假装拦，
 * 而是 fixtures（充当后端）就拒绝。这样页面无法绕过，
 * 也避免"前端绿、后端红"的假验收。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

interface SpRecord {
  sp_no: string
  tenant_id: string
  sp_name: string
  status: string
  path: 'A' | 'B'
  contract: boolean
  rate_confirm: boolean
  deposit_rule: boolean
  kyc_passed: boolean
  channel_count: number
  source_count: number
  trial_started_at: string | null
  trial_expire_at: string | null
  merchant_count: number
}

const SPS = new Map<string, SpRecord>()
let seq = 10

function capabilityNote(row: SpRecord): string {
  if (row.status === 'ACTIVE') return '前置三件齐备，可正常代客进件。'
  if (row.status === 'TRIAL') {
    return '试用期：可登录、可开沙箱、可建试用商户；不能收真钱，不含分账/白标/批量导出。'
  }
  const gaps: string[] = []
  if (!row.contract) gaps.push('合同')
  if (!row.rate_confirm) gaps.push('费率确认书')
  if (!row.deposit_rule) gaps.push('保证金规则')
  return gaps.length > 0
    ? `可登录但**不能代客进件**：缺 ${gaps.join('、')}。补齐后才能置启用。`
    : '前置已齐，可置启用。'
}

function toResult(row: SpRecord) {
  return {
    sp_no: row.sp_no,
    tenant_id: row.tenant_id,
    sp_name: row.sp_name,
    status: row.status,
    prerequisites: {
      contract_effective: row.contract,
      rate_confirm_effective: row.rate_confirm,
      deposit_rule_configured: row.deposit_rule
    },
    capability_note: capabilityNote(row)
  }
}

export const spOnboardFixtureRoutes: readonly FixtureRoute[] = [
  {
    method: 'POST',
    path: '/v1/admin/sp/onboard/submit',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      if (!body['sp_name']) return rejected('企业名称必填')
      if (!body['license_no']) return rejected('统一社会信用代码必填')
      if (!body['legal_name']) return rejected('法人姓名必填')
      if (!body['contact_mobile']) return rejected('联系人手机号必填')
      if (body['path'] !== 'A') return rejected('平台建号只支持 A 商务路径；自助注册请走服务商端')

      seq += 1
      const spNo = `SP2026${String(seq).padStart(4, '0')}`
      const row: SpRecord = {
        sp_no: spNo,
        tenant_id: `t${seq}`,
        sp_name: String(body['sp_name']),
        // 建档完成但前置未齐 → 停在 PENDING，不直接 ACTIVE。
        status: 'PENDING',
        path: 'A',
        contract: false,
        rate_confirm: false,
        deposit_rule: false,
        kyc_passed: false,
        channel_count: 0,
        source_count: 0,
        trial_started_at: null,
        trial_expire_at: null,
        merchant_count: 0
      }
      SPS.set(spNo, row)
      return ok(toResult(row))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/onboard/review',
    handler: (request) => {
      const body = request.body as { sp_no?: string; approved?: boolean; comment?: string } | null
      if (!body?.sp_no) return rejected('服务商编号必填')
      const row = SPS.get(body.sp_no)
      if (!row) return rejected('服务商不存在')
      if (!body.approved) {
        row.status = 'REJECTED'
        return ok(toResult(row))
      }
      if (!body.comment || body.comment.trim().length < 2) {
        return rejected('审核意见至少 2 个字：留档要能说明依据')
      }
      row.kyc_passed = true
      return ok(toResult(row))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/onboard/prerequisites',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.['sp_no']) return rejected('服务商编号必填')
      const row = SPS.get(String(body['sp_no']))
      if (!row) return rejected('服务商不存在')
      row.contract = Boolean(body['contract_effective'])
      row.rate_confirm = Boolean(body['rate_confirm_effective'])
      row.deposit_rule = Boolean(body['deposit_rule_configured'])
      return ok(toResult(row))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/onboard/assign',
    handler: (request) => {
      const body = request.body as
        | { sp_no?: string; channel_codes?: string[]; source_nos?: string[] }
        | null
      if (!body?.sp_no) return rejected('服务商编号必填')
      const row = SPS.get(body.sp_no)
      if (!row) return rejected('服务商不存在')
      row.channel_count = body.channel_codes?.length ?? 0
      row.source_count = body.source_nos?.length ?? 0
      if (row.channel_count === 0) return rejected('至少分配一个渠道，否则服务商无事可做')
      return ok({
        sp_no: row.sp_no,
        channel_count: row.channel_count,
        source_count: row.source_count
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/onboard/activate',
    handler: (request) => {
      const body = request.body as { sp_no?: string } | null
      if (!body?.sp_no) return rejected('服务商编号必填')
      const row = SPS.get(body.sp_no)
      if (!row) return rejected('服务商不存在')
      // 前置三件是硬门：缺任一件不得启用。
      const gaps: string[] = []
      if (!row.contract) gaps.push('合同未生效')
      if (!row.rate_confirm) gaps.push('费率确认书未生效')
      if (!row.deposit_rule) gaps.push('保证金应缴规则未配置')
      if (gaps.length > 0) return rejected(`前置未齐，不能启用：${gaps.join('、')}`)
      if (row.channel_count === 0) return rejected('未分配渠道，不能启用')
      row.status = 'ACTIVE'
      return ok(toResult(row))
    }
  },
  {
    method: 'POST',
    path: '/v1/sp/onboard/register',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      if (!body['sp_name']) return rejected('企业名称必填')
      if (!body['license_no']) return rejected('统一社会信用代码必填')
      // 同一主体查重：按统一社会信用代码。
      for (const row of SPS.values()) {
        if (row.sp_name === body['sp_name'] && row.status !== 'REJECTED') {
          return rejected('该主体已注册。请登录原账号，或联系商务处理。')
        }
      }
      seq += 1
      const spNo = `SP2026${String(seq).padStart(4, '0')}`
      const start = new Date()
      const expire = new Date(start.getTime() + TRIAL_DAYS * 86_400_000)
      const row: SpRecord = {
        sp_no: spNo,
        tenant_id: `t${seq}`,
        sp_name: String(body['sp_name']),
        status: 'TRIAL',
        path: 'B',
        contract: false,
        rate_confirm: false,
        deposit_rule: false,
        kyc_passed: false,
        channel_count: 1,
        source_count: 1,
        trial_started_at: start.toISOString(),
        trial_expire_at: expire.toISOString(),
        merchant_count: 0
      }
      SPS.set(spNo, row)
      return ok({
        tenant_id: row.tenant_id,
        sp_no: row.sp_no,
        sp_name: row.sp_name,
        status: row.status,
        started_at: start.toISOString(),
        expire_at: expire.toISOString(),
        remaining_days: TRIAL_DAYS,
        sandbox_only: true,
        merchant_count: 0,
        merchant_limit: 3,
        source_count: 1,
        source_limit: 2,
        convert_requirements: {
          contract: false,
          rate_confirm: false,
          deposit_rule: false,
          kyc_passed: false
        }
      })
    }
  },
  {
    method: 'GET',
    path: '/v1/sp/onboard/trial-status',
    handler: () => {
      // 演示用：返回一个已运行 24 天的试用租户，剩余 6 天（已进入提醒窗口）。
      const start = new Date(Date.now() - 24 * 86_400_000)
      const expire = new Date(start.getTime() + TRIAL_DAYS * 86_400_000)
      return ok({
        tenant_id: 't301',
        sp_no: 'SP20260099',
        sp_name: '试用中的服务商（示例）',
        status: 'TRIAL',
        started_at: start.toISOString(),
        expire_at: expire.toISOString(),
        remaining_days: trialRemainingDays(expire.toISOString()),
        sandbox_only: true,
        merchant_count: 2,
        merchant_limit: 3,
        source_count: 1,
        source_limit: 2,
        convert_requirements: {
          contract: true,
          rate_confirm: false,
          deposit_rule: false,
          kyc_passed: true
        }
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/sp/onboard/convert',
    handler: () => {
      // 四项齐备才允许转正；这是 §5.1.1 明确的分界线。
      return rejected(
        '转正需四项齐备：合同、费率确认书、保证金规则、主体尽调。当前缺：费率确认书、保证金规则。'
      )
    }
  }
]
