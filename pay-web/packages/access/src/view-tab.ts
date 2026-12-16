import { computed, ref, type ComputedRef, type Ref } from 'vue'
import { useRoute, useRouter, type RouteLocationNormalizedLoaded, type Router } from 'vue-router'

/**
 * `?tab=` 视图状态绑定（规范 §10.6、§4.2.2）。
 *
 * 为什么单独抽一个 composable：
 * 1. **URL 是唯一真源**：菜单点 `?tab=capability` 与页内切「能力矩阵」必须落到
 *    同一个 URL，否则两处状态会分叉（规范 §4.2 的一致性校验要求）；
 * 2. **单测友好**：页面在未注入 router 的环境（组件单测）下也要能渲染默认视图，
 *    不能因为 `useRoute()` 拿不到注入就整页报错（旧实现直接 `route.query` 必炸）。
 *
 * 参数是「URL 值 ↔ 内部 key」双向映射：URL 用 kebab-case（与 `menu-tree-v7.json`
 * 一致），内部 key 用简洁标识，两者解耦后改 URL 形态不影响页面逻辑。
 */
export interface ViewTabOptions<K extends string> {
  /** 默认 key（无 `tab` 参数时）。 */
  readonly fallback: K
  readonly urlToKey: Readonly<Record<string, K>>
  readonly keyToUrl: Readonly<Record<K, string>>
  /** query 参数名，默认 `tab`。 */
  readonly param?: string
}

export interface ViewTabApi<K extends string> {
  readonly active: ComputedRef<K>
  readonly items: ComputedRef<K[]>
  /** 切视图：写入 URL（`replace`，不堆历史）。无 router 时只改本地状态。 */
  set(key: K): void
  /** URL 里带了当前无权限/不认识的 tab 值（供页面降级为默认视图）。 */
  readonly unknown: ComputedRef<boolean>
}

export function useViewTab<K extends string>(options: ViewTabOptions<K>): ViewTabApi<K> {
  const param = options.param ?? 'tab'

  // 单测环境没有 router 注入时，`useRoute()` 返回 undefined（Vue 只 warn 不 throw）。
  const route = useRoute() as RouteLocationNormalizedLoaded | undefined
  const router = useRouter() as Router | undefined
  const local = ref<K>(options.fallback) as Ref<K>

  const raw = computed<string>(() => {
    const value = route?.query?.[param]
    return typeof value === 'string' ? value : ''
  })

  const active = computed<K>(() => {
    if (!route) return local.value
    if (!raw.value) return options.fallback
    return options.urlToKey[raw.value] ?? options.fallback
  })

  const unknown = computed(() => Boolean(raw.value) && !(raw.value in options.urlToKey))

  const items = computed<K[]>(() => Object.values(options.urlToKey))

  function set(key: K): void {
    if (!route || !router) {
      local.value = key
      return
    }
    const next: Record<string, string> = {}
    for (const [name, value] of Object.entries(route.query)) {
      if (name === param) continue
      if (typeof value === 'string') next[name] = value
    }
    const url = options.keyToUrl[key] ?? ''
    if (url) next[param] = url
    void router.replace({ path: route.path, query: next })
  }

  return { active, items, set, unknown }
}
