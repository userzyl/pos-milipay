import { ref, shallowRef, type Ref, type ShallowRef } from 'vue'
import type { PageResult, QueryParams } from '@pos-web/request'

/**
 * 列表页状态机（F11 §4.1、§6.3）。
 *
 * 页面只负责 fetcher 与视图；加载/空/错、分页与请求序号收敛在此。
 * 不缓存业务长态，不跨页面共享。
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
  setPage(nextPage: number): Promise<void>
}

function errorText(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

/** 非分页列表：接口返回 List 时使用。 */
export function useList<T>(fetcher: () => Promise<T[]>): ListState<T> {
  const rows = shallowRef<T[]>([])
  const status = ref<ListStatus>('loading')
  const errorMessage = ref('')
  let sequence = 0

  async function load(): Promise<void> {
    const current = ++sequence
    status.value = 'loading'
    errorMessage.value = ''
    try {
      const data = await fetcher()
      if (current !== sequence) return
      rows.value = data
      status.value = data.length > 0 ? 'ready' : 'empty'
    } catch (caught) {
      if (current !== sequence) return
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
  const pageSize = ref(options.pageSize ?? 20)
  const status = ref<ListStatus>('loading')
  const errorMessage = ref('')
  const query = ref<QueryParams>({})
  let sequence = 0

  async function load(): Promise<void> {
    const current = ++sequence
    status.value = 'loading'
    errorMessage.value = ''
    try {
      const data = await fetcher({
        ...query.value,
        page: page.value,
        page_size: pageSize.value
      })
      if (current !== sequence) return
      rows.value = data.list
      total.value = data.total
      status.value = data.list.length > 0 ? 'ready' : 'empty'
    } catch (caught) {
      if (current !== sequence) return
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

  async function setPage(nextPage: number): Promise<void> {
    page.value = nextPage
    await load()
  }

  return { rows, status, errorMessage, total, page, pageSize, load, search, reset, setPage }
}
