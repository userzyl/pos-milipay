import { describe, expect, it, vi } from 'vitest'
import { effectScope } from 'vue'
import type { PageResult, QueryParams } from '@pos-web/request'
import { useList, usePagedList, type PagedListState } from './list-state'

interface Row {
  readonly id: number
}

function pageOf(id: number): PageResult<Row> {
  return { list: [{ id }], total: 11, has_more: id < 3 }
}

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

describe('usePagedList 防错算法', () => {
  it('代次自增：旧筛选 / 旧页码的慢响应不覆盖新结果', async () => {
    const slow = deferred<PageResult<Row>>()
    const fast = deferred<PageResult<Row>>()
    const fetcher = vi.fn((query: QueryParams): Promise<PageResult<Row>> => {
      return query.page === 1 ? slow.promise : fast.promise
    })
    const state = usePagedList(fetcher, { pageSize: 5 })

    const pendingPage1 = state.load()
    const pendingPage2 = state.setPage(2)

    fast.resolve(pageOf(2))
    slow.resolve(pageOf(1))
    await Promise.all([pendingPage1, pendingPage2])

    expect(state.page.value).toBe(2)
    expect(state.rows.value).toEqual([{ id: 2 }])
    expect(state.status.value).toBe('ready')
  })

  it('卸载作废：scope 停止后到达的响应不再写 state', async () => {
    const pending = deferred<PageResult<Row>>()
    const fetcher = vi.fn((): Promise<PageResult<Row>> => pending.promise)
    let state!: PagedListState<Row>
    const scope = effectScope()
    scope.run(() => {
      state = usePagedList(fetcher)
    })

    const loading = state.load()
    scope.stop()
    pending.resolve(pageOf(1))
    await loading

    expect(state.rows.value).toEqual([])
    expect(fetcher).toHaveBeenCalledTimes(1)
  })

  it('无 active scope 时可直接调用，不抛错也不打 warning', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    const fetcher = vi.fn(async (): Promise<PageResult<Row>> => pageOf(1))
    // 本用例本身就在 scope 外（vitest 顶层），这里不应触发 onScopeDispose 警告
    const state = usePagedList(fetcher)
    await expect(state.load()).resolves.toBeUndefined()
    expect(state.rows.value).toEqual([{ id: 1 }])
    expect(warn).not.toHaveBeenCalled()
    warn.mockRestore()
  })

  it('删除后收敛：末页删空自动回退上一页并重新加载', async () => {
    const fetcher = vi.fn(async (query: QueryParams): Promise<PageResult<Row>> => pageOf(Number(query.page ?? 1)))
    const state = usePagedList(fetcher, { pageSize: 5 })
    await state.setPage(3)

    // 模拟「删除成功、总数与本页行同步收敛后」状态
    state.total.value = 10
    state.rows.value = []
    const changed = await state.afterDelete()

    expect(changed).toBe(true)
    expect(state.page.value).toBe(2)
    expect(fetcher).toHaveBeenLastCalledWith(expect.objectContaining({ page: 2, page_size: 5 }))
  })

  it('删除后收敛：第一页删空不回退，显式剩余数优先进页内行数', async () => {
    const fetcher = vi.fn(async (query: QueryParams): Promise<PageResult<Row>> => pageOf(Number(query.page ?? 1)))
    const state = usePagedList(fetcher, { pageSize: 5 })
    await state.load()

    await expect(state.afterDelete()).resolves.toBe(false)
    expect(state.page.value).toBe(1)
    expect(fetcher).toHaveBeenCalledTimes(1)

    await state.setPage(3)
    state.rows.value = [{ id: 99 }]
    await expect(state.afterDelete(0)).resolves.toBe(true)
    expect(state.page.value).toBe(2)
  })
})

describe('useList 卸载作废', () => {
  it('非分页列表同样丢弃卸载后到达的响应', async () => {
    const pending = deferred<Row[]>()
    const fetcher = vi.fn((): Promise<Row[]> => pending.promise)
    let state!: ReturnType<typeof useList<Row>>
    const scope = effectScope()
    scope.run(() => {
      state = useList(fetcher)
    })

    const loading = state.load()
    scope.stop()
    pending.resolve([{ id: 1 }])
    await loading

    expect(state.rows.value).toEqual([])
  })
})
