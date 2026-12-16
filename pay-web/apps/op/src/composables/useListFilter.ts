import { computed, reactive, type Ref } from 'vue'

/**
 * 列表页的「关键字 + 状态」筛选（前端筛选）。
 *
 * ## 为什么做成 composable 而不是每页写一遍
 *
 * 13 个列表页缺搜索框，每个页面自己写一遍会有 13 份略有差异的实现：
 * 有的不 trim、有的忘大小写、有的重置漏字段。抽成一个后续加搜索只需一行。
 *
 * ## 为什么在前端筛（而不是调接口）
 *
 * 这批列表端点（`/v1/admin/channel/list`、`/v1/admin/risk/rules` 等）**不接受筛选参数**，
 * 且后端是冻结面不能改。前端筛是唯一可行解 —— 但必须做到：
 * 1. 不改变"数据从哪来"（仍然一次全量拉取）
 * 2. 筛选条件、空结果文案要能让用户看懂（筛掉了多少条要有提示）
 *
 * ## 关于"是否要把筛选项限制在少量枚举"
 *
 * 状态枚举走字典（`statusLabel(kind, code)`）翻成中文，下拉里不出现英文码 ——
 * 这条是硬要求（用户提过多次）。所以 `statusKind` 必填，强制调用方给字典名。
 */
export interface ListFilterOptions<T> {
  /**
   * 关键字要匹配的字段。
   *
   * 传函数而不是字段名数组：页面知道"哪些字段该被搜到"
   * （渠道页是 编码+名称，规则页是 名称+备注），让每个页面自己决定。
   */
  searchable: (row: T) => ReadonlyArray<string | null | undefined>
  /** 状态字段取值。 */
  statusOf?: (row: T) => string | null | undefined
  /**
   * 可选的状态值列表（顺序即下拉顺序）。
   * 不传则不给状态下拉 —— 有些页面的状态是自由文本（如"备注"），不该硬造选项。
   */
  statusOptions?: readonly string[]
}

export interface ListFilterState {
  keyword: string
  status: string
}

/**
 * @param rows 原始行（通常是 `useList` / `ref` 的结果）
 * @param options 匹配规则
 * @returns `state` 可直接 v-model 到输入框；`visible` 是筛选后的行；`clear()` 重置
 */
export function useListFilter<T>(rows: Ref<readonly T[]>, options: ListFilterOptions<T>) {
  const state = reactive<ListFilterState>({ keyword: '', status: '' })

  const visible = computed<readonly T[]>(() => {
    const kw = state.keyword.trim().toLowerCase()
    const st = state.status
    if (!kw && !st) return rows.value
    return rows.value.filter((row) => {
      if (st && options.statusOf) {
        if (String(options.statusOf(row) ?? '') !== st) return false
      }
      if (!kw) return true
      // 任一字段含关键字即命中；字段为 null/undefined 视作空串
      return options.searchable(row).some((field) => String(field ?? '').toLowerCase().includes(kw))
    })
  })

  /** 是否处于"筛了但没结果"的状态 —— 空态文案要区分"本来就没有"和"筛没了"。 */
  const filteredOut = computed<boolean>(
    () => (state.keyword.trim() !== '' || state.status !== '') && visible.value.length === 0 && rows.value.length > 0
  )

  function clear(): void {
    state.keyword = ''
    state.status = ''
  }

  return { state, visible, filteredOut, clear }
}
