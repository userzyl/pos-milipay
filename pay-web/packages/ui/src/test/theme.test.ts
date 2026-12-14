import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  THEME_STORAGE_KEY,
  applyTheme,
  initTheme,
  nextPreference,
  prefersDark,
  readThemePreference,
  resolveTheme,
  setThemePreference,
  watchSystemTheme
} from '../theme'

const originalMatchMedia = globalThis.matchMedia

function stubMatchMedia(matches: boolean): void {
  globalThis.matchMedia = ((query: string) => ({
    matches,
    media: query,
    onchange: null,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
    dispatchEvent: vi.fn()
  })) as unknown as typeof globalThis.matchMedia
}

beforeEach(() => {
  localStorage.clear()
  delete document.documentElement.dataset.theme
  document.documentElement.classList.remove('is-theme-switching')
})

afterEach(() => {
  globalThis.matchMedia = originalMatchMedia
  vi.restoreAllMocks()
})

describe('theme 偏好读取', () => {
  it('无存储时回退 auto', () => {
    expect(readThemePreference()).toBe('auto')
  })

  it('读取已保存的合法偏好', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'dark')
    expect(readThemePreference()).toBe('dark')
  })

  it('非法值回退 auto，不抛错', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'neon')
    expect(readThemePreference()).toBe('auto')
  })
})

describe('theme 解析', () => {
  it('显式偏好直接生效', () => {
    expect(resolveTheme('light')).toBe('light')
    expect(resolveTheme('dark')).toBe('dark')
  })

  it('auto 跟随系统深色', () => {
    stubMatchMedia(true)
    expect(prefersDark()).toBe(true)
    expect(resolveTheme('auto')).toBe('dark')
  })

  it('auto 在系统浅色下解析为 light', () => {
    stubMatchMedia(false)
    expect(resolveTheme('auto')).toBe('light')
  })
})

describe('theme 应用', () => {
  it('写到 html 的 data-theme 上是解析后的具体值，不是 auto', () => {
    stubMatchMedia(true)
    applyTheme(resolveTheme('auto'))
    expect(document.documentElement.dataset.theme).toBe('dark')
  })

  it('setThemePreference 持久化并立即生效', () => {
    setThemePreference('dark')
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')
  })

  it('setThemePreference 切换时加过渡类', () => {
    setThemePreference('light')
    expect(document.documentElement.classList.contains('is-theme-switching')).toBe(true)
  })

  it('initTheme 首屏不加过渡类（避免闪一下）', () => {
    initTheme('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(document.documentElement.classList.contains('is-theme-switching')).toBe(false)
  })
})

describe('theme 轮转', () => {
  it('light → dark → auto → light', () => {
    expect(nextPreference('light')).toBe('dark')
    expect(nextPreference('dark')).toBe('auto')
    expect(nextPreference('auto')).toBe('light')
  })
})

describe('watchSystemTheme', () => {
  it('无 matchMedia 时返回可调用的空函数', () => {
    globalThis.matchMedia = undefined as unknown as typeof globalThis.matchMedia
    const off = watchSystemTheme(() => {})
    expect(typeof off).toBe('function')
    expect(() => off()).not.toThrow()
  })

  it('有 matchMedia 时注册并返回取消订阅', () => {
    const addEventListener = vi.fn()
    const removeEventListener = vi.fn()
    globalThis.matchMedia = ((query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addEventListener,
      removeEventListener,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      dispatchEvent: vi.fn()
    })) as unknown as typeof globalThis.matchMedia

    const off = watchSystemTheme(() => {})
    expect(addEventListener).toHaveBeenCalledWith('change', expect.any(Function))
    off()
    expect(removeEventListener).toHaveBeenCalledWith('change', expect.any(Function))
  })
})
