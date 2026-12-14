import type { SessionRuntime } from '@pos-web/access'

let runtime: SessionRuntime | null = null

/**
 * 会话运行时注册器（F10 §7 第 4 步）。
 *
 * 只在 `main.ts` 装配一次；页面通过 `session()` 取 http 与 auth，
 * 避免各页面自行创建客户端或 store。
 */
export function registerSession(next: SessionRuntime): SessionRuntime {
  runtime = next
  return runtime
}

export function session(): SessionRuntime {
  if (!runtime) {
    throw new Error('会话运行时尚未装配，请检查 main.ts 装配顺序')
  }
  return runtime
}
