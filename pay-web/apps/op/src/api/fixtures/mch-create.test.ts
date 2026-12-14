import { describe, expect, it } from 'vitest'
import { mchCreateFixtureRoutes } from './mch-create'
import {
  FORBIDDEN_CATEGORIES,
  findForbiddenCategory,
  isLicenseNoFormat,
  precheckMchCreate
} from '../mch-create'

/**
 * 间连商户建档第 ① 步（§6.3）的校验。
 *
 * 重点测**唯一性是真拦**：如果 fixtures 只做提示性校验，
 * 页面看起来一切正常，但从没验证过重复执照会被后端拒绝——
 * 这类"假绿"是验收最容易漏的。
 */
function call(body: unknown) {
  const route = mchCreateFixtureRoutes.find((r) => r.path === '/v1/admin/mch/create')
  if (!route) throw new Error('缺 /v1/admin/mch/create 路由')
  return route.handler({ query: new Map(), body } as never) as {
    data?: unknown
    code?: string
    message?: string
  }
}

const base = {
  sp_no: 'SP20260001',
  mch_name: '测试间连商户',
  license_no: '91110000MA01TESTXX',
  legal_name: '张三',
  contact_name: '李四',
  contact_mobile: '13800138000',
  category_code: '5812'
}

describe('建档必填与格式', () => {
  it('缺必填项逐条列出，不返回笼统失败', () => {
    const res = call({ sp_no: 'SP20260001' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('商户名称')
    expect(res.message).toContain('统一社会信用代码')
    expect(res.message).toContain('经营类目')
  })

  it('执照格式不合法被拒', () => {
    const res = call({ ...base, license_no: 'abc' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('格式不正确')
  })

  it('该函数与前端预校验同口径', () => {
    expect(isLicenseNoFormat('91110000MA01TESTXX')).toBe(true)
    expect(isLicenseNoFormat('abc')).toBe(false)
    expect(precheckMchCreate({ ...base, mch_name: '' })).toContain('商户名称')
    expect(precheckMchCreate(base)).toEqual([])
  })
})

describe('同服务商下执照唯一（必须真拦）', () => {
  it('同一服务商下同一执照号第二次建档被拒，并指出占用方', () => {
    // 种子里已占用 SP20260001 下的 91110108MA01CD9E1F。
    const first = call({ ...base, license_no: '91110108MA01CD9E1F' })
    expect(first.code).toBeTruthy()
    expect(first.message).toContain('同服务商下执照唯一')
    expect(first.message).toContain('M202600001')
  })

  it('不同服务商可用同一执照号（连锁品牌可被多家代理）', () => {
    const res = call({ ...base, sp_no: 'SP_OTHER_9', license_no: '91110108MA01CD9E1F' })
    expect(res.code).toBeUndefined()
    expect((res.data as { status: string }).status).toBe('DRAFT')
  })

  it('新建成功后，同执照同服务商再建被拒（落库的占用要生效）', () => {
    const license = '91310000MA01UNIQ11'
    const first = call({ ...base, license_no: license })
    expect(first.code).toBeUndefined()
    const mchNo = (first.data as { mch_no: string }).mch_no

    const second = call({ ...base, license_no: license })
    expect(second.code).toBeTruthy()
    // 占用方应是刚建的那一个，而不是种子里预置的。
    expect(second.message).toContain(mchNo)
  })
})

describe('类目禁入（只能拒绝，不能警告放行）', () => {
  it('禁入清单非空，每条都带原因', () => {
    expect(FORBIDDEN_CATEGORIES.length).toBeGreaterThan(0)
    for (const item of FORBIDDEN_CATEGORIES) {
      expect(item.reason.length).toBeGreaterThan(6)
    }
  })

  it('按类目码能命中，非禁入返回 null', () => {
    expect(findForbiddenCategory('7995')?.name).toBe('赌博与博彩')
    expect(findForbiddenCategory('5812')).toBeNull()
  })

  it('提交禁入类目被拒，并说明"不是风控偏好"', () => {
    const res = call({ ...base, license_no: '91310000MA01FORB11', category_code: '7995' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('禁入类目')
    expect(res.message).toContain('不是风控偏好')
  })
})

describe('建档结果', () => {
  it('状态是 DRAFT 不是 ACTIVE，且下一步指向代客进件', () => {
    const res = call({ ...base, license_no: '91310000MA01DRAFTA' })
    expect(res.code).toBeUndefined()
    const data = res.data as { status: string; next_step: string; checks: unknown[] }
    expect(data.status).toBe('DRAFT')
    expect(data.next_step).toContain('代客进件')
    // 三项校验结论都要给，运营才知道"查了什么、通过没有"。
    expect(data.checks).toHaveLength(3)
  })
})
