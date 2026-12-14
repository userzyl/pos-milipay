import antdTheme from 'antdv-next/dist/theme/index'
import type { ThemeConfig } from 'antdv-next/dist/config-provider/context'
import { onBeforeUnmount, ref, type Ref } from 'vue'
import type { ResolvedTheme } from './theme'

/**
 * Ant Design v6 品牌主题桥。
 *
 * 为什么需要这一层：全局视觉由 `global.css` 的 CSS 变量定，组件库（antdv-next）
 * 自带一套 CSS-in-JS 令牌。两套令牌各写各的必然漂移，所以这里把「端的强调色 +
 * 明暗 + 圆角/字阶/控件高度」一次性映射成 `ThemeConfig`，组件库与自研组件共用
 * 同一份视觉决策。
 *
 * 约束：只做映射，不读 DOM、不发请求、不持有状态；主题变化由调用方传入。
 */
export type ConsoleEnd = 'op' | 'sp' | 'mch' | 'dm'

/** 四端强调色与 `global.css` 的 `:root[data-end]` 保持同值，改一处必须改两处。 */
export const END_BRAND_COLOR: Readonly<Record<ConsoleEnd, string>> = {
  op: '#4f46e5',
  sp: '#0d9488',
  mch: '#db2777',
  dm: '#65a30d'
}

const FONT_FAMILY =
  "'Inter', 'PingFang SC', 'HarmonyOS Sans SC', 'MiSans', 'Source Han Sans SC', 'Noto Sans SC', 'Microsoft YaHei', -apple-system, 'Segoe UI', sans-serif"

/** 根据「解析后的主题 + 端」生成组件库主题；纯函数，便于单测。 */
export function buildAntdTheme(
  resolved: ResolvedTheme,
  end: ConsoleEnd = 'op'
): ThemeConfig {
  const dark = resolved === 'dark'
  const primary = END_BRAND_COLOR[end]
  const text = dark ? '#e8edf7' : '#0f172a'
  const textSecondary = dark ? '#93a2ba' : '#5b6b82'
  const textTertiary = dark ? '#6b7a93' : '#8b98ad'
  const container = dark ? '#111827' : '#ffffff'
  const elevated = dark ? '#16203a' : '#ffffff'
  const layoutBg = dark ? '#0b1120' : '#f4f6fb'
  const border = dark ? 'rgba(148, 163, 184, 0.24)' : '#d5dce8'
  const borderSecondary = dark ? 'rgba(148, 163, 184, 0.14)' : '#e5e9f2'

  return {
    algorithm: dark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
    token: {
      colorPrimary: primary,
      colorLink: primary,
      colorInfo: primary,
      colorText: text,
      colorTextSecondary: textSecondary,
      colorTextTertiary: textTertiary,
      colorBgBase: dark ? '#0b1120' : '#ffffff',
      colorBgContainer: container,
      colorBgElevated: elevated,
      colorBgLayout: layoutBg,
      colorBorder: border,
      colorBorderSecondary: borderSecondary,
      colorSplit: borderSecondary,
      borderRadius: 6,
      borderRadiusLG: 8,
      borderRadiusSM: 4,
      fontFamily: FONT_FAMILY,
      fontSize: 14,
      controlHeight: 34,
      controlHeightSM: 28,
      controlHeightLG: 40,
      wireframe: false,
      motionDurationFast: '0.12s',
      motionDurationMid: '0.2s',
      motionDurationSlow: '0.32s'
    },
    components: {
      Layout: {
        headerBg: 'transparent',
        siderBg: dark ? '#0d1424' : '#ffffff',
        bodyBg: 'transparent'
      },
      Menu: {
        itemBg: 'transparent',
        subMenuItemBg: 'transparent',
        itemHeight: 38,
        itemBorderRadius: 8,
        itemMarginInline: 8,
        itemSelectedBg: dark ? 'rgba(129, 140, 248, 0.14)' : 'rgba(79, 70, 229, 0.08)',
        itemSelectedColor: primary,
        itemHoverBg: dark ? 'rgba(255, 255, 255, 0.05)' : 'rgba(15, 23, 42, 0.04)',
        activeBarBorderWidth: 0
      },
      Button: {
        fontWeight: 600,
        primaryShadow: 'none',
        defaultShadow: 'none'
      },
      Table: {
        headerBg: dark ? '#0f1629' : '#f8fafc',
        headerColor: textSecondary,
        rowHoverBg: dark ? 'rgba(255, 255, 255, 0.04)' : 'rgba(79, 70, 229, 0.04)',
        borderColor: borderSecondary
      },
      Card: {
        headerBg: 'transparent',
        colorBorderSecondary: borderSecondary
      },
      Input: {
        activeShadow: '0 0 0 3px rgba(79, 70, 229, 0.16)'
      },
      Drawer: {
        colorBgElevated: elevated
      },
      Modal: {
        contentBg: elevated,
        headerBg: elevated
      }
    }
  }
}

/**
 * 订阅 `<html data-theme>`，返回响应式主题。
 *
 * 主题按钮在 `ConsoleLayout` 内、ConfigProvider 在外层 `App.vue`，两层之间没有
 * props 通道；用 MutationObserver 订阅根节点属性是最小耦合的同步方式。
 * 无 DOM（SSR / 单测）时返回传入的初值，不做任何副作用。
 */
export function useResolvedTheme(initial: ResolvedTheme = 'light'): Ref<ResolvedTheme> {
  const root = globalThis.document?.documentElement
  const read = (): ResolvedTheme =>
    root?.dataset.theme === 'dark' ? 'dark' : root?.dataset.theme === 'light' ? 'light' : initial
  const current = ref<ResolvedTheme>(read())

  if (!root || typeof MutationObserver === 'undefined') return current

  const observer = new MutationObserver(() => {
    current.value = read()
  })
  observer.observe(root, { attributes: true, attributeFilter: ['data-theme'] })
  onBeforeUnmount(() => observer.disconnect())
  return current
}
