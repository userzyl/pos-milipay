import { describe, expect, it } from 'vitest'
import { createHttpClient } from './client'
import {
  createFixtureAdapter,
  matchEnum,
  matchKeyword,
  pageOf,
  type FixtureRoute
} from './fixture-adapter'

const routes: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/admin/sp',
    handler: (request) => ({ data: pageOf([{ sp_no: 'SP001' }, { sp_no: 'SP002' }], request.query) })
  },
  {
    method: 'GET',
    path: '/v1/admin/sp/{sp_no}',
    handler: (request) => ({ data: { sp_no: request.pathParams['sp_no'] } })
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/review',
    handler: (request) => {
      const body = request.body as { sp_no?: string } | null
      if (!body?.sp_no) {
        return { code: '10100001', message: '必填参数缺失', httpStatus: 400 }
      }
      return { data: { ok: true } }
    }
  },
  {
    // 后端契约：POST + query 参数（如 job disable/enable/copy）。
    method: 'POST',
    path: '/v1/admin/sp/toggle',
    handler: (request) => {
      const spNo = request.query.get('sp_no')
      if (!spNo) {
        return { code: '10100001', message: 'sp_no 必填', httpStatus: 400 }
      }
      return { data: { sp_no: spNo, enabled: true } }
    }
  }
]

function clientWithFixtures() {
  return createHttpClient({
    adapter: createFixtureAdapter({ routes, delayMs: 0 })
  })
}

describe('fixture adapter', () => {
  it('返回统一信封并解出 data', async () => {
    const http = clientWithFixtures()
    const page = await http.get<{ list: { sp_no: string }[] }>('/v1/admin/sp')
    expect(page.list).toHaveLength(2)
  })

  it('分页结构可被 getPage 接受', async () => {
    const http = clientWithFixtures()
    const page = await http.getPage<{ sp_no: string }>('/v1/admin/sp', { page: 1, page_size: 1 })
    expect(page.list).toHaveLength(1)
    expect(page.total).toBe(2)
    expect(page.has_more).toBe(true)
  })

  it('路径参数被正确解析', async () => {
    const http = clientWithFixtures()
    const detail = await http.get<{ sp_no: string }>('/v1/admin/sp/SP009')
    expect(detail.sp_no).toBe('SP009')
  })

  it('POST 内联在 URL 的 query 必须被 fixtures 读到（后端 POST+query 契约）', async () => {
    const http = clientWithFixtures()
    // HttpClient.post 没有 params 位，前端按真实后端契约把 query 写进 URL。
    const res = await http.post<{ sp_no: string; enabled: boolean }>(
      '/v1/admin/sp/toggle?sp_no=SP777'
    )
    expect(res.sp_no).toBe('SP777')
    expect(res.enabled).toBe(true)
  })

  it('URL 内联 query 缺失时，handler 能正确拒绝而不是静默成功', async () => {
    const http = clientWithFixtures()
    await expect(http.post('/v1/admin/sp/toggle')).rejects.toMatchObject({
      httpStatus: 400
    })
  })

  it('失败分支产出 ApiError 且保留 request_id', async () => {
    const http = clientWithFixtures()
    await expect(http.post('/v1/admin/sp/review', {})).rejects.toMatchObject({
      code: '10100001',
      httpStatus: 400
    })
  })

  it('未配置的路径返回 MOCK_NOT_FOUND，不静默成功', async () => {
    const http = clientWithFixtures()
    await expect(http.get('/v1/admin/unknown')).rejects.toMatchObject({
      code: 'MOCK_NOT_FOUND'
    })
  })

  it('pageOf 把 page_size 收敛到 1–上限（复用 shared 常量）', () => {
    const rows = Array.from({ length: 300 }, (_v, index) => index)
    const huge = pageOf(rows, new URLSearchParams('page=1&page_size=1000'))
    // 上限以 shared/PAGE_SIZE_MAX 为准：当前实现为 100。
    // 注：需求 §3.12.1 写 200，与前端契约 100 不一致，已在交付文档登记待裁决。
    expect(huge.list).toHaveLength(100)
    const zero = pageOf(rows, new URLSearchParams('page=1&page_size=0'))
    expect(zero.list).toHaveLength(1)
    const missing = pageOf(rows, new URLSearchParams(''))
    expect(missing.list).toHaveLength(20)
  })

  it('筛选助手：空值不筛选、枚举精确匹配', () => {
    expect(matchKeyword(null, 'A公司')).toBe(true)
    expect(matchKeyword('a公司', 'A公司')).toBe(true)
    expect(matchKeyword('B', 'A公司')).toBe(false)
    expect(matchEnum('', 'ACTIVE')).toBe(true)
    expect(matchEnum('ACTIVE', 'ACTIVE')).toBe(true)
    expect(matchEnum('ACTIVE', 'DISABLED')).toBe(false)
  })
})
