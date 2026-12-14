/**
 * 主题控制器（浅色 / 深色 / 跟随系统）。
 *
 * 视觉规范见 docs/design/视觉设计系统-20261208.md §2.4。
 * 责任边界：只写 `<html data-theme>` 与 localStorage，不碰任何业务状态、不发请求。
 *
 * 为什么放在 `@pos-web/ui`：主题是纯视觉能力，四端共用；放在 access 会污染会话层的职责，
 * 放在各端 `src/` 会复制四份并漂移。
 */

export type ThemePreference = 'light' | 'dark' | 'auto'
export type ResolvedTheme = 'light' | 'dark'

/**
 * 产品默认皮肤：深色「流光玻璃」。
 *
 * 只在「没有任何用户偏好」时生效；用户切换后以 localStorage 为准。
 * 读取函数仍保留 `auto` 作为可显式传入的缺省，避免影响既有调用与测试。
 */
export const DEFAULT_THEME_PREFERENCE: ThemePreference = 'dark'

/** localStorage 键名固定；改动会让既有用户的偏好在升级后丢失。 */
export const THEME_STORAGE_KEY = 'pos-web:theme'

const PREFERENCE_SET: readonly ThemePreference[] = ['light', 'dark', 'auto']

/** 主题切换时给根节点加的类，用于 240ms 颜色过渡；切完移除，避免长列表持续重绘。 */
const SWITCHING_CLASS = 'is-theme-switching'

function isPreference(value: unknown): value is ThemePreference {
  return typeof value === 'string' && (PREFERENCE_SET as readonly string[]).includes(value)
}

/** 读取用户偏好；存储不可用或值非法时回退 `fallback`（默认 auto，不抛错，隐私模式下也能跑）。 */
export function readThemePreference(fallback: ThemePreference = 'auto'): ThemePreference {
  try {
    const raw = globalThis.localStorage?.getItem(THEME_STORAGE_KEY)
    return isPreference(raw) ? raw : fallback
  } catch {
    return fallback
  }
}

/** 系统是否偏好深色；无 matchMedia（SSR / 老环境）时按浅色处理。 */
export function prefersDark(): boolean {
  try {
    return globalThis.matchMedia?.('(prefers-color-scheme: dark)')?.matches === true
  } catch {
    return false
  }
}

/** 把偏好解析成实际生效的主题。`auto` 依赖系统设置。 */
export function resolveTheme(preference: ThemePreference): ResolvedTheme {
  if (preference === 'auto') return prefersDark() ? 'dark' : 'light'
  return preference
}

/**
 * 把主题写到 `<html>`。
 * 只写解析后的具体值（light / dark），不写 auto：
 * 否则同一套深色声明要在 CSS 里写两遍（`[data-theme='dark']` 与媒体查询），必然漂移。
 */
export function applyTheme(theme: ResolvedTheme, options: { animate?: boolean } = {}): void {
  const root = globalThis.document?.documentElement
  if (!root) return

  const animate = options.animate === true
  if (animate) {
    root.classList.add(SWITCHING_CLASS)
    globalThis.setTimeout?.(() => root.classList.remove(SWITCHING_CLASS), 320)
  }

  root.dataset.theme = theme
}

/** 保存偏好并立即生效。 */
export function setThemePreference(preference: ThemePreference): ResolvedTheme {
  try {
    globalThis.localStorage?.setItem(THEME_STORAGE_KEY, preference)
  } catch {
    /* 存储不可用时仅本次生效，不阻断交互 */
  }
  const resolved = resolveTheme(preference)
  applyTheme(resolved, { animate: true })
  return resolved
}

/**
 * 首屏应用主题。`animate` 默认关：首屏颜色跳变会让用户以为页面闪了一下。
 * 返回解析后的主题，便于调用方同步 UI 状态。
 */
export function initTheme(preference: ThemePreference = readThemePreference()): ResolvedTheme {
  const resolved = resolveTheme(preference)
  applyTheme(resolved)
  return resolved
}

/**
 * 订阅系统主题变化；仅在偏好为 `auto` 时才应响应。
 * 返回取消订阅函数（无 matchMedia 时返回空函数，调用方不必判空）。
 */
export function watchSystemTheme(onChange: (theme: ResolvedTheme) => void): () => void {
  let media: MediaQueryList | undefined
  try {
    media = globalThis.matchMedia?.('(prefers-color-scheme: dark)')
  } catch {
    return () => {}
  }
  if (!media) return () => {}

  const handler = (event: MediaQueryListEvent): void => onChange(event.matches ? 'dark' : 'light')
  media.addEventListener('change', handler)
  return () => media?.removeEventListener('change', handler)
}

/** 在 light → dark → auto 之间轮转，用于单键切换按钮。 */
export function nextPreference(current: ThemePreference): ThemePreference {
  if (current === 'light') return 'dark'
  if (current === 'dark') return 'auto'
  return 'light'
}

/** 切换按钮的可读名与图标文案（不引入图标库，用字符保持体积）。 */
export const THEME_LABEL: Readonly<Record<ThemePreference, string>> = {
  light: '浅色',
  dark: '深色',
  auto: '跟随系统'
}

export const THEME_GLYPH: Readonly<Record<ThemePreference, string>> = {
  light: '☀',
  dark: '☾',
  auto: '◐'
}
