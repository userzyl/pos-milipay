import { computed, ref, shallowRef, type Ref, type ShallowRef } from 'vue'
import { usePagedList, type PagedListOptions, type PagedListState } from '@pos-web/access'
import { createIdempotencyKey } from '@pos-web/shared'
import type { PageResult, QueryParams } from '@pos-web/request'

/**
 * 标准 CRUD 数据层（对照 ruoyi `useCrud`）。
 *
 * ## 为什么要有这一层
 *
 * `usePagedList` 只管「列表怎么读」；一个 CRUD 页还要处理「怎么写」：
 * 提交按钮的 loading、详情抽屉的 loading、写成功后刷新与删后页码收敛。
 * 这些如果每页各写一遍，最容易出现的是**两个写操作共用一个 loading**
 * （点保存时整张表转圈）和**删完末页变空表**。
 *
 * ## 三态分离（本 composable 的核心契约）
 *
 * - `listLoading`：只跟列表请求走，来自 `status === 'loading'`；
 * - `submitLoading`：只包 create/update/remove，不碰列表状态；
 * - `detailLoading`：只包 `loadDetail`，不与前两者互相污染。
 *
 * ## 不改现有契约
 *
 * 基于 `usePagedList` 组合，完全透传它的 `rows/status/page/pageSize/load/search/reset/setPage`
 * 与新增的 `afterDelete`；`CrudPage.vue` 仍然是无状态展示壳，本文件不碰它。
 */

/** 写服务：由页面按业务端点注入，签名与 ruoyi 的 service 对齐。 */
export interface CrudService<T, ID = string> {
  create?(payload: unknown, idempotencyKey?: string): Promise<T>
  update?(payload: unknown, idempotencyKey?: string): Promise<T>
  remove?(id: ID): Promise<void>
}

export interface UseCrudPageOptions<T, ID = string> extends PagedListOptions {
  /** 列表读取函数，直接透传给 usePagedList。 */
  fetchList: (query: QueryParams) => Promise<PageResult<T>>
  /** 写操作集合；缺哪个方法，对应的 action 就抛可读错误。 */
  service: CrudService<T, ID>
  /** 写成功后是否自动刷新列表，默认 true。 */
  reloadAfterMutation?: boolean
}

export interface CrudPageState<T, ID = string> extends PagedListState<T> {
  readonly listLoading: Readonly<Ref<boolean>>
  readonly submitLoading: Readonly<Ref<boolean>>
  readonly detailLoading: Readonly<Ref<boolean>>
  readonly detail: ShallowRef<T | null>
  /** 等价于 load()，给页面一个语义化别名。 */
  refresh(): Promise<void>
  create(payload: unknown, idempotencyKey?: string): Promise<T>
  update(payload: unknown, idempotencyKey?: string): Promise<T>
  remove(id: ID): Promise<void>
  /** 详情自行取数：service 不含 read，避免强塞一个用不上的契约。 */
  loadDetail(fetcher: () => Promise<T>): Promise<void>
}

function requireAction(
  service: CrudService<unknown, unknown>,
  key: 'create' | 'update' | 'remove'
): (...args: unknown[]) => Promise<unknown> {
  const action = service[key]
  if (typeof action !== 'function') {
    throw new Error(`当前页面没有配置 ${key} 写操作，请检查 service 注入。`)
  }
  return action as (...args: unknown[]) => Promise<unknown>
}

export function useCrudPage<T, ID = string>(
  options: UseCrudPageOptions<T, ID>
): CrudPageState<T, ID> {
  const {
    fetchList,
    service,
    pageSize,
    reloadAfterMutation = true
  } = options

  const list = usePagedList(fetchList, { pageSize })
  const submitLoading = ref(false)
  const detailLoading = ref(false)
  const detail = shallowRef<T | null>(null)

  /** 列表 loading 不独立持状态，直接派生，避免两处 loading 不同步。 */
  const listLoading = computed(() => list.status.value === 'loading')

  async function refresh(): Promise<void> {
    await list.load()
  }

  async function withSubmit<R>(run: () => Promise<R>): Promise<R> {
    submitLoading.value = true
    try {
      return await run()
    } finally {
      submitLoading.value = false
    }
  }

  async function create(payload: unknown, idempotencyKey?: string): Promise<T> {
    const action = requireAction(service as CrudService<unknown, unknown>, 'create')
    return withSubmit(async () => {
      const saved = (await action(payload, idempotencyKey ?? createIdempotencyKey())) as T
      if (reloadAfterMutation) await list.load()
      return saved
    })
  }

  async function update(payload: unknown, idempotencyKey?: string): Promise<T> {
    const action = requireAction(service as CrudService<unknown, unknown>, 'update')
    return withSubmit(async () => {
      const saved = (await action(payload, idempotencyKey ?? createIdempotencyKey())) as T
      if (reloadAfterMutation) await list.load()
      return saved
    })
  }

  async function remove(id: ID): Promise<void> {
    const action = requireAction(service as CrudService<unknown, unknown>, 'remove')
    await withSubmit(async () => {
      await action(id)
      if (reloadAfterMutation) {
        // 先让删除反映到本地计数，再交给 access 层的页码收敛算法
        if (list.total.value > 0) list.total.value -= 1
        const reloaded = await list.afterDelete()
        if (!reloaded) await list.load()
      }
    })
  }

  async function loadDetail(fetcher: () => Promise<T>): Promise<void> {
    detailLoading.value = true
    try {
      detail.value = await fetcher()
    } finally {
      detailLoading.value = false
    }
  }

  return {
    ...list,
    listLoading,
    submitLoading,
    detailLoading,
    detail,
    refresh,
    create,
    update,
    remove,
    loadDetail
  }
}
