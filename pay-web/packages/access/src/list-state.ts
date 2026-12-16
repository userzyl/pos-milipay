import { getCurrentScope, onScopeDispose, ref, shallowRef, type Ref, type ShallowRef } from 'vue'
import type { PageResult, QueryParams } from '@pos-web/request'

/**
 * 列表页状态机（F11 §4.1、§6.3）。
 *
 * 页面只负责 fetcher 与视图；加载/空/错、分页与请求收敛在此。
 * 不缓存业务长态，不跨页面共享。
 *
 * ## 三条防错算法（对照 ruoyi `hooks/web/useTable`）
 *
 * 1. **代次自增**：每次 `load()` 领一个 generation，异步返回时只接受最新代次；
 *    慢响应（旧筛选 / 旧页码）不会盖掉用户当前看到的结果。
 * 2. **卸载作废**：组件 scope 停止后到达的响应一律丢弃。没有 active scope 时
 *    （纯脚本调用 / SSR）静默跳过注册，不抛错也不打 warning。
 * 3. **删除后页码收敛**：`afterDelete()` 在末页删空时自动回退一页重新加载，
 *    避免"删完一条就空表、其实上一页还有数据"的假空态。
 *
 * 原有 `load/search/reset/setPage` 的行为与返回类型保持不变；上面三条是内部增强
 * 加一个可选的 `afterDelete()` 方法，既有调用方无需改动。
 */

export type ListStatus = 'loading' | 'ready' | 'empty' | 'error'

export interface ListState<T> {
  readonly rows: ShallowRef<T[]>
  readonly status: Ref<ListStatus>
  readonly errorMessage: Ref<string>
  load(): Promise<void>
}

export interface PagedListState<T> extends ListState<T> {
  readonly total: Ref<number>
  readonly page: Ref<number>
  readonly pageSize: Ref<number>
  search(query: QueryParams): Promise<void>
  reset(): Promise<void>
  /** 翻页；若同时传入每页条数（5–10），改条数并回到第 1 页重新加载。 */
  setPage(nextPage: number, nextPageSize?: number): Promise<void>
  /**
   * 删除一条后的页码收敛。
   *
   * @param remainingOnPage 删除后本页剩余条数；不传则读当前 `rows.length`。
   * @returns 是否发生了回退并重新加载（没回退时调用方无需重复 load）。
   */
  afterDelete(remainingOnPage?: number): Promise<boolean>
}

function errorText(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

/**
 * 代次计数 + 卸载作废。
 *
 * `getCurrentScope()` 判空是必须的：`onScopeDispose` 在没有 active scope 时
 * 会打一条 warning，而很多单测/工具函数是在 scope 外直接调 composable 的。
 */
function useRequestGeneration() {
  let generation = 0
  let disposed = false
  const scope = getCurrentScope()
  if (scope) {
    onScopeDispose(() => {
      disposed = true
      generation += 1
    })
  }
  return {
    next(): number {
      generation += 1
      return generation
    },
    isCurrent(current: number): boolean {
      return !disposed && current === generation
    }
  }
}

/** 非分页列表：接口返回 List 时使用。 */
export function useList<T>(fetcher: () => Promise<T[]>): ListState<T> {
  const rows = shallowRef<T[]>([])
  const status = ref<ListStatus>('loading')
  const errorMessage = ref('')
  const request = useRequestGeneration()

  async function load(): Promise<void> {
    const current = request.next()
    status.value = 'loading'
    errorMessage.value = ''
    try {
      const data = await fetcher()
      if (!request.isCurrent(current)) return
      rows.value = data
      status.value = data.length > 0 ? 'ready' : 'empty'
    } catch (caught) {
      if (!request.isCurrent(current)) return
      rows.value = []
      errorMessage.value = errorText(caught)
      status.value = 'error'
    }
  }

  return { rows, status, errorMessage, load }
}

export interface PagedListOptions {
  readonly pageSize?: number
}

/** 分页列表：接口返回 `{list,total,has_more}` 时使用。 */
export function usePagedList<T>(
  fetcher: (query: QueryParams) => Promise<PageResult<T>>,
  options: PagedListOptions = {}
): PagedListState<T> {
  const rows = shallowRef<T[]>([])
  const total = ref(0)
  const page = ref(1)
  const pageSize = ref(options.pageSize ?? 5)
  const status = ref<ListStatus>('loading')
  const errorMessage = ref('')
  const query = ref<QueryParams>({})
  const request = useRequestGeneration()

  async function load(): Promise<void> {
    const current = request.next()
    status.value = 'loading'
    errorMessage.value = ''
    try {
      const data = await fetcher({
        ...query.value,
        page: page.value,
        page_size: pageSize.value
      })
      if (!request.isCurrent(current)) return
      rows.value = data.list
      total.value = data.total
      status.value = data.list.length > 0 ? 'ready' : 'empty'
    } catch (caught) {
      if (!request.isCurrent(current)) return
      rows.value = []
      total.value = 0
      errorMessage.value = errorText(caught)
      status.value = 'error'
    }
  }

  async function search(next: QueryParams): Promise<void> {
    query.value = { ...next }
    page.value = 1
    await load()
  }

  async function reset(): Promise<void> {
    query.value = {}
    page.value = 1
    await load()
  }

  async function setPage(nextPage: number, nextPageSize?: number): Promise<void> {
    if (typeof nextPageSize === 'number' && Number.isFinite(nextPageSize)) {
      const size = Math.min(10, Math.max(5, Math.round(nextPageSize)))
      if (size !== pageSize.value) {
        pageSize.value = size
        page.value = 1
        await load()
        return
      }
    }
    page.value = nextPage
    await load()
  }

  /** 删除后：本页删空且不是第一页 → 回退到上一页（不超过剩余数据的末页）重新加载。 */
  async function afterDelete(remainingOnPage?: number): Promise<boolean> {
    const remaining =
      typeof remainingOnPage === 'number' && Number.isFinite(remainingOnPage)
        ? remainingOnPage
        : rows.value.length
    const lastPage = Math.max(1, Math.ceil(Math.max(0, total.value - 1) / pageSize.value))
    const currentPage = page.value
    let target = currentPage
    if (remaining <= 0 && currentPage > 1) {
      target = Math.min(currentPage - 1, lastPage)
    } else if (currentPage > lastPage) {
      target = lastPage
    }
    if (target === currentPage) return false
    page.value = target
    await load()
    return true
  }

  return {
    rows,
    status,
    errorMessage,
    total,
    page,
    pageSize,
    load,
    search,
    reset,
    setPage,
    afterDelete
  }
}
