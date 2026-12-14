import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { TRIAL_DAYS, trialRemainingDays, type TrialConvertRequirements } from '@pos-web/shared'

/**
 * 服务商端 · 自助开通与试用 fixtures（需求 §5.1.1）。
 *
 * 这一组把"重复注册直接拒绝"做成**真的会拒**：不是前端提示，而是
 * fixtures（充当后端）返回 400。按统一社会信用代码查重，命中即拒。
 *
 * 拒绝文案**只说"该主体已注册"，不提示原账号归属人**——需求原文明确
 * "不提示原账号归属人，避免信息泄露"。写上"已被 138****8000 注册"
 * 等于把该主体与一个手机号的对应关系泄露给任何知道信用代码的人。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

interface TrialRecord {
  readonly tenant_id: string
  sp_no: string
  sp_name: string
  status: string
  readonly license_no: string
  started_at: string
  expire_at: string
  convert_requirements: TrialConvertRequirements
}

const start = new Date(Date.now() - 24 * 86_400_000)
const expire = new Date(start.getTime() + TRIAL_DAYS * 86_400_000)

/** 演示租户：已跑 24 天、剩 6 天，正好落在「到期前 7 天」提醒窗口内。 */
const TRIALS = new Map<string, TrialRecord>([
  [
    'SP20260099',
    {
      tenant_id: 't301',
      sp_no: 'SP20260099',
      sp_name: '长尾服务商（试用中）',
      status: 'TRIAL',
      license_no: '91310000MA1K35QX8N',
      started_at: start.toISOString(),
      expire_at: expire.toISOString(),
      convert_requirements: {
        contract: true,
        rate_confirm: false,
        deposit_rule: false,
        kyc_passed: true
      }
    }
  ]
])

/** 当前会话对应的试用主体（演示固定为上面那家）。 */
const CURRENT_SP_NO = 'SP20260099'

let seq = 300

function statusOf(row: TrialRecord) {
  return {
    tenant_id: row.tenant_id,
    sp_no: row.sp_no,
    sp_name: row.sp_name,
    status: row.status,
    started_at: row.started_at,
    expire_at: row.expire_at,
    remaining_days: trialRemainingDays(row.expire_at),
    sandbox_only: row.status === 'TRIAL',
    merchant_count: 2,
    merchant_limit: 3,
    source_count: 1,
    source_limit: 2,
    convert_requirements: row.convert_requirements
  }
}

export const spOnboardFixtureRoutes: readonly FixtureRoute[] = [
  {
    method: 'POST',
    path: '/v1/sp/onboard/register',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      const licenseNo = String(body['license_no'] ?? '').trim().toUpperCase()
      const spName = String(body['sp_name'] ?? '').trim()
      if (!spName) return rejected('企业名称必填')
      if (!licenseNo) return rejected('统一社会信用代码必填')
      if (!body['contact_mobile']) return rejected('联系手机号必填')
      if (!body['email']) return rejected('联系邮箱必填')

      // 同一主体查重：按统一社会信用代码，命中即拒；不透露原账号归属人。
      for (const row of TRIALS.values()) {
        if (row.license_no === licenseNo && row.status !== 'REJECTED') {
          return rejected('该主体已注册。请登录原账号，或联系商务处理。')
        }
      }

      seq += 1
      const now = new Date()
      const row: TrialRecord = {
        tenant_id: `t${seq}`,
        sp_no: `SP2026${String(seq).padStart(4, '0')}`,
        sp_name: spName,
        status: 'TRIAL',
        license_no: licenseNo,
        started_at: now.toISOString(),
        expire_at: new Date(now.getTime() + TRIAL_DAYS * 86_400_000).toISOString(),
        convert_requirements: {
          contract: false,
          rate_confirm: false,
          deposit_rule: false,
          kyc_passed: false
        }
      }
      TRIALS.set(row.sp_no, row)
      return ok(statusOf(row))
    }
  },
  {
    method: 'GET',
    path: '/v1/sp/onboard/trial-status',
    handler: () => {
      const row = TRIALS.get(CURRENT_SP_NO)
      return row ? ok(statusOf(row)) : rejected('当前租户不是试用主体')
    }
  },
  {
    method: 'POST',
    path: '/v1/sp/onboard/convert',
    handler: () => {
      const row = TRIALS.get(CURRENT_SP_NO)
      if (!row) return rejected('当前租户不是试用主体')
      const gaps: string[] = []
      const req = row.convert_requirements
      if (!req.contract) gaps.push('合同未生效')
      if (!req.rate_confirm) gaps.push('费率确认书未生效')
      if (!req.deposit_rule) gaps.push('保证金规则未配置')
      if (!req.kyc_passed) gaps.push('主体尽调未通过')
      // 四项齐备才允许转正：这是 §5.1.1 明确的分界线。
      if (gaps.length > 0) {
        return rejected(`转正需四项齐备：合同、费率确认书、保证金规则、主体尽调。当前缺：${gaps.join('、')}。`)
      }
      row.status = 'ACTIVE'
      return ok({
        tenant_id: row.tenant_id,
        status: 'ACTIVE',
        note: '已转正式。生产号源交易从零起算，沙箱数据保留用于回归，两者不混算。'
      })
    }
  }
]
