import { describe, expect, it, vi } from 'vitest'
import type { PageResult, QueryParams } from '@pos-web/request'
import { useCrudPage } from './useCrudPage'

interface Row {
  readonly id: string
  readonly name: string
}

function row(id: string): Row {
  return { id, name: `服务商 ${id}` }
}

function pageResult(page: number): PageResult<Row> {
  return { list: [row(String(page))], total: 11, has_more: page < 3 }
}

describe('useCrudPage 三态分离与删后收敛', () => {
  it('提交 loading 不污染列表 loading，写成功后自动刷新', async () => {
    let resolveSubmit!: (value: Row) => void
    const submitted = new Promise<Row>((resolve) => {
      resolveSubmit = resolve
    })
    const fetchList = vi.fn(async (): Promise<PageResult<Row>> => pageResult(1))
    const service = { create: vi.fn((): Promise<Row> => submitted) }
    const state = useCrudPage({ fetchList, service })

    await state.load()
    expect(state.listLoading.value).toBe(false)

    const pending = state.create({ name: '新服务商' })
    expect(state.submitLoading.value).toBe(true)
    expect(state.listLoading.value).toBe(false)

    resolveSubmit(row('new'))
    await pending
    expect(state.submitLoading.value).toBe(false)
    expect(fetchList).toHaveBeenCalledTimes(2)
    expect(service.create).toHaveBeenCalledTimes(1)
  })

  it('删除后页码收敛：末页删空回退上一页，不再整页空白', async () => {
    const fetchList = vi.fn(async (query: QueryParams): Promise<PageResult<Row>> => {
      return pageResult(Number(query.page ?? 1))
    })
    const service = { remove: vi.fn(async (): Promise<void> => {}) }
    const state = useCrudPage({ fetchList, service, pageSize: 5 })
    await state.setPage(3)

    state.total.value = 10
    state.rows.value = []
    await state.remove('3')

    expect(service.remove).toHaveBeenCalledWith('3')
    expect(state.page.value).toBe(2)
    expect(fetchList).toHaveBeenLastCalledWith(expect.objectContaining({ page: 2, page_size: 5 }))
  })

  it('详情 loading 独立于提交与列表，且可重复取数', async () => {
    const fetchList = vi.fn(async (): Promise<PageResult<Row>> => pageResult(1))
    let resolveDetail!: (value: Row) => void
    const detailRequest = new Promise<Row>((resolve) => {
      resolveDetail = resolve
    })
    const state = useCrudPage({ fetchList, service: {} })

    const pending = state.loadDetail(() => detailRequest)
    expect(state.detailLoading.value).toBe(true)
    expect(state.submitLoading.value).toBe(false)

    resolveDetail(row('detail'))
    await pending
    expect(state.detailLoading.value).toBe(false)
    expect(state.detail.value).toEqual(row('detail'))
  })

  it('缺少写操作时给出可读错误，且 loading 能复位', async () => {
    const fetchList = vi.fn(async (): Promise<PageResult<Row>> => pageResult(1))
    const state = useCrudPage({ fetchList, service: {} })

    await expect(state.update({ id: '1' })).rejects.toThrow('没有配置 update 写操作')
    expect(state.submitLoading.value).toBe(false)
  })
})
