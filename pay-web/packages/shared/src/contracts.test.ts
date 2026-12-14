import { describe, expect, it } from 'vitest'
import { actionForCode, isPermissionTypeCode, parseErrorCode } from './error-code'
import { createId, createIdempotencyKey, createRequestId } from './idempotency'
import { isSensitiveField, maskMobile, maskSecret } from './mask'
import { resolveStatus } from './status'
import { clampPage, clampPageSize, isPermissionCode } from './validation'

describe('error-code', () => {
  it('按 8 位四段解析', () => {
    expect(parseErrorCode('70300005')).toEqual({
      domain: '70',
      type: '3',
      retryable: '0',
      serial: '0005'
    })
    expect(parseErrorCode('0')).toBeNull()
  })

  it('权限类型位 3 覆盖 403 与横向同形 404', () => {
    expect(isPermissionTypeCode('70300002')).toBe(true)
    expect(isPermissionTypeCode('10100001')).toBe(false)
  })

  it('action 由码值决定：关键业务码不漏、未知码才回退 NONE', () => {
    expect(actionForCode('70300005')).toBe('NONE')
    expect(actionForCode('80500002')).toBe('RETRY')
    expect(actionForCode('10200003')).toBe('SWITCH_PAYMENT_METHOD')
    expect(actionForCode('10200005')).toBe('RETRY')
    expect(actionForCode('10400001')).toBe('RETRY')
    expect(actionForCode('10400004')).toBe('SWITCH_PAYMENT_METHOD')
    expect(actionForCode('10500003')).toBe('RETRY')
    expect(actionForCode('99999999')).toBe('NONE')
  })
})

describe('status', () => {
  it('未知状态原样显示，不判失败', () => {
    expect(resolveStatus('payment', 'CHANNEL_UNKNOWN')).toEqual({
      code: 'CHANNEL_UNKNOWN',
      label: 'CHANNEL_UNKNOWN',
      tone: 'default'
    })
  })

  it('已知状态映射中文与色调', () => {
    expect(resolveStatus('payment', 'PAYING')).toEqual({
      code: 'PAYING',
      label: '支付中',
      tone: 'processing'
    })
  })

  it('标准未知态 UNKNOWN 必须显示「处理中」，不得显示失败或英文代码', () => {
    // 业务层 G2、需求 §18.2 硬规则 2：渠道未给终态时显示「处理中」。
    // 显示「失败」会让用户重复付款；显示英文代码等于没解释。
    const view = resolveStatus('payment', 'UNKNOWN')
    expect(view.label).toBe('处理中')
    expect(view.label).not.toContain('失败')
    expect(view.label).not.toBe('UNKNOWN')
    expect(view.tone).not.toBe('error')
  })

  it('租户五态与 04:78 对齐且不与商户字典混用', () => {
    const expected = {
      TRIAL: ['试用', 'warning'],
      ACTIVE: ['正式', 'success'],
      ARREARS: ['欠费', 'warning'],
      FROZEN: ['冻结', 'warning'],
      CLOSED: ['注销', 'default']
    } as const
    for (const [code, [label, tone]] of Object.entries(expected)) {
      expect(resolveStatus('tenant', code)).toEqual({ code, label, tone })
      expect(resolveStatus('merchant', code).label).not.toBe(label)
    }
    expect(resolveStatus('tenantAdmission', 'REJECTED')).toEqual({
      code: 'REJECTED',
      label: '拒绝',
      tone: 'error'
    })
  })
})

describe('validation', () => {
  it('分页收敛到 1–100，默认 20', () => {
    expect(clampPageSize(undefined)).toBe(20)
    expect(clampPageSize(0)).toBe(1)
    expect(clampPageSize(500)).toBe(100)
    expect(clampPage(0)).toBe(1)
  })

  it('权限码格式校验', () => {
    expect(isPermissionCode('trade.payment.create')).toBe(true)
    expect(isPermissionCode('finance.settlement.confirm')).toBe(true)
    expect(isPermissionCode('invalid')).toBe(false)
  })
})

describe('idempotency', () => {
  it('可注入 uuid 源；降级实现仍带前缀', () => {
    expect(createId('req', () => 'fixed')).toBe('req_fixed')
    expect(createRequestId(() => 'fixed')).toBe('req_fixed')
    expect(createIdempotencyKey(() => 'fixed')).toBe('idem_fixed')
    expect(createRequestId(undefined)).toMatch(/^req_/)
  })
})

describe('mask', () => {
  it('手机号与密钥只保留必要位', () => {
    expect(maskMobile('13800138000')).toBe('138****8000')
    expect(maskSecret('abcd1234')).toBe('****1234')
    expect(maskSecret('abc')).toBe('***')
  })

  it('敏感字段清单按 snake_case 命中', () => {
    for (const field of [
      'app_secret',
      'password',
      'old_password',
      'new_password',
      'id_card_no',
      'legal_person_id_no',
      'bank_card_no',
      'settlement_account_no',
      'channel_cost',
      'cost_rate',
      'cost_fen'
    ]) {
      expect(isSensitiveField(field)).toBe(true)
    }
    expect(isSensitiveField('mch_name')).toBe(false)
    expect(isSensitiveField('cost_rate_display')).toBe(false)
  })
})
