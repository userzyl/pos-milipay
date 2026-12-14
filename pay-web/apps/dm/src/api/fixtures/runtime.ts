import { createFixtureAdapter, type FixtureRoute } from '@pos-web/request'

/**
 * 端内 fixtures 装配（见 docs/前端交付分解与共同基准 §4）。
 *
 * 为什么放在端内而不是共享包：开关判断读 `import.meta.env`，只有端有 `vite/client` 类型；
 * 共享包保持与构建环境无关，才能在纯 Node 下单测。
 *
 * 开关语义：
 * - `import.meta.env.PROD` 为真时**永不启用**，防止线上返回假数据；
 * - `VITE_USE_FIXTURES=false` 显式关闭，回到真实网络；
 * - 其余情况默认开启，保证本地无后端也能完整验收页面。
 */
export function fixturesEnabled(): boolean {
  if (import.meta.env.PROD) return false
  const flag: string | undefined = import.meta.env.VITE_USE_FIXTURES
  if (flag === undefined) return true
  return flag !== 'false' && flag !== '0'
}

/**
 * 构造注入给 `createSessionRuntime` 的适配器。
 *
 * 关闭或路由表为空时返回 `undefined`，此时 `createHttpClient` 用 axios 默认适配器（真实网络）。
 */
export function buildFixtureAdapter(routes: readonly FixtureRoute[]) {
  if (!fixturesEnabled() || routes.length === 0) return undefined
  return createFixtureAdapter({ routes, delayMs: 90 })
}
