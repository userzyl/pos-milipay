import antdTheme from 'antdv-next/dist/theme/index'
import type { ThemeConfig } from 'antdv-next/dist/config-provider/context'
import { onBeforeUnmount, ref, type Ref } from 'vue'
import type { ResolvedTheme } from './theme'

/**
 * Ant Design v6 品牌主题桥（V7「Precision Console」）。
 *
 * 为什么需要这一层：全局视觉由 `global.css` 的 CSS 变量定，组件库（antdv-next）
 * 自带一套 CSS-in-JS 令牌。两套令牌各写各的必然漂移，所以这里把「端的强调色 +
 * 明暗 + 表面阶梯 + 圆角/字阶/控件高度/阴影」一次性映射成 `ThemeConfig`，
 * 组件库与自研组件共用同一份视觉决策。
 *
 * 五条映射原则（与 global.css 逐条对应，改一处必须改两处）：
 *   1. 只映射「语义角色」，不逐个控件调样式；控件差异由组件 token 少量兜底。
 *   2. 颜色全部取自 V7 的 L0~L3 表面阶梯（见下方 LIGHT / DARK 常量）。
 *   3. 圆角沿用 V7 的 4/6/10，组件库不再自己算。
 *   4. 阴影只用 V7 的 shadow-1/2/3，禁止组件库自带的发光外挂。
 *   5. 动效时长与 V7 三档（110 / 180 / 300ms）对齐。
 *
 * 约束：只做映射，不读 DOM、不发请求、不持有状态；主题变化由调用方传入。
 */
export type ConsoleEnd = 'op' | 'sp' | 'mch' | 'dm'

/** 四端强调色与 `global.css` 的 `:root[data-end]` 保持同值，改一处必须改两处。 */
export const END_BRAND_COLOR: Readonly<Record<ConsoleEnd, string>> = {
  op: '#4f46e5',
  sp: '#0b7a6e',
  mch: '#be185d',
  dm: '#56701a'
}

/** 深色皮肤的四端强调色，与 `:root[data-theme='dark'][data-end]` 同值。 */
const END_BRAND_COLOR_DARK: Readonly<Record<ConsoleEnd, string>> = {
  op: '#8b93f8',
  sp: '#2dd4bf',
  mch: '#f472b6',
  dm: '#a3e635'
}

/** 主色底上的前景色：深色皮肤用近黑同色系，实测 6.6:1 ~ 11.5:1。 */
const END_ON_ACCENT_DARK: Readonly<Record<ConsoleEnd, string>> = {
  op: '#0b0f1f',
  sp: '#04211e',
  mch: '#320a1c',
  dm: '#141d05'
}

const FONT_FAMILY =
  "'Inter', 'PingFang SC', 'HarmonyOS Sans SC', 'MiSans', 'Source Han Sans SC', 'Noto Sans SC', 'Microsoft YaHei', -apple-system, 'Segoe UI', sans-serif"

const FONT_FAMILY_MONO =
  "'JetBrains Mono', 'SF Mono', 'Cascadia Mono', ui-monospace, Consolas, monospace"

/**
 * V7 浅色表面阶梯（对应 global.css 的 `:root`）。
 * 抽成常量是为了让「三级表面 + 三级墨」在一处可读，避免函数体内散落魔法值。
 */
const LIGHT = {
  surface0: '#eef1f6',
  surface1: '#ffffff',
  surface2: '#f7f9fc',
  surface3: '#ffffff',
  surfaceHead: '#f4f6fb',
  ink1: '#0f172a',
  ink2: '#344054',
  ink3: '#5a6779',
  ink4: '#767f90',
  border: 'rgba(16, 24, 40, 0.14)',
  borderSoft: 'rgba(16, 24, 40, 0.08)',
  up: '#127a4a',
  down: '#c62b3f',
  warn: '#9a5b06',
  info: '#1a56db',
  mask: 'rgba(9, 12, 20, 0.42)',
  highlight: '#1f2937'
} as const

/** V7 深色表面阶梯（对应 global.css 的 `:root[data-theme='dark']`）。 */
const DARK = {
  surface0: '#080b12',
  surface1: '#0f1626',
  surface2: '#0b111c',
  surface3: '#1b2436',
  surfaceHead: '#1c2740',
  ink1: '#e9eef8',
  ink2: '#c2cbdb',
  ink3: '#93a0b5',
  ink4: '#7b8798',
  border: 'rgba(148, 163, 184, 0.22)',
  borderSoft: 'rgba(148, 163, 184, 0.10)',
  up: '#4ade80',
  down: '#f87171',
  warn: '#fbbf24',
  info: '#60a5fa',
  mask: 'rgba(3, 5, 10, 0.68)',
  highlight: '#232d41'
} as const

/** 根据「解析后的主题 + 端」生成组件库主题；纯函数，便于单测。 */
export function buildAntdTheme(
  resolved: ResolvedTheme,
  end: ConsoleEnd = 'op'
): ThemeConfig {
  const dark = resolved === 'dark'
  const skin = dark ? DARK : LIGHT
  const primary = dark ? END_BRAND_COLOR_DARK[end] : END_BRAND_COLOR[end]
  const onPrimary = dark ? END_ON_ACCENT_DARK[end] : '#ffffff'
  const focusRing = dark ? `0 0 0 3px rgba(139, 147, 248, 0.32)` : '0 0 0 3px rgba(79, 70, 229, 0.24)'
  const selectedBg = dark ? 'rgba(139, 147, 248, 0.14)' : 'rgba(79, 70, 229, 0.08)'
  const hoverBg = dark ? 'rgba(255, 255, 255, 0.05)' : 'rgba(16, 24, 40, 0.04)'
  /* 与 global.css 的 --row-hover / --row-selected 同值。
   * 深色下必须比浅色强一档：4%/12% 在 #0f1626 上的对比只有 1.10/1.20，
   * 属于"存在但看不见"的区间（见诊断 §2.5）。 */
  const rowHover = dark ? 'rgba(255, 255, 255, 0.08)' : 'rgba(79, 70, 229, 0.04)'
  const rowSelected = dark ? 'rgba(139, 147, 248, 0.22)' : 'rgba(79, 70, 229, 0.07)'

  return {
    algorithm: dark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
    token: {
      /* ── 语义色：语义与色相一一绑定，只换明度不换色相 ─────────── */
      colorPrimary: primary,
      colorLink: primary,
      colorLinkHover: dark ? END_BRAND_COLOR_DARK[end] : END_BRAND_COLOR[end],
      colorInfo: skin.info,
      colorSuccess: skin.up,
      colorWarning: skin.warn,
      colorError: skin.down,

      /* ── 文字：三级墨 + 辅助（与 global.css 同值，实测 ≥4.5:1） ── */
      colorText: skin.ink1,
      colorTextHeading: skin.ink1,
      colorTextSecondary: skin.ink3,
      colorTextTertiary: skin.ink4,
      colorTextQuaternary: skin.ink4,
      colorTextDescription: skin.ink3,
      colorTextPlaceholder: skin.ink4,
      colorTextLabel: skin.ink3,

      /* ── 表面：L0 布局底 / L1 容器 / L3 浮层，深色靠明度分层 ───── */
      colorBgBase: skin.surface1,
      colorBgLayout: skin.surface0,
      colorBgContainer: skin.surface1,
      colorBgElevated: skin.surface3,
      colorBgSpotlight: skin.highlight,
      colorBgMask: skin.mask,

      /* ── 描边：半透明墨，任何底色上都不发灰 ──────────────── */
      colorBorder: skin.border,
      colorBorderSecondary: skin.borderSoft,
      colorSplit: skin.borderSoft,
      colorFillSecondary: skin.surface2,
      colorFillTertiary: skin.surface2,

      /* ── 形状：V7 三档圆角 4 / 6 / 10 ────────────────── */
      borderRadius: 6,
      borderRadiusXS: 4,
      borderRadiusSM: 4,
      borderRadiusLG: 10,
      lineWidth: 1,

      /* ── 排印：14 正文、12 辅助、20 标题；行高 1.6 ──────────── */
      fontFamily: FONT_FAMILY,
      fontFamilyCode: FONT_FAMILY_MONO,
      fontSize: 14,
      fontSizeSM: 12,
      fontSizeLG: 15,
      fontSizeHeading1: 30,
      fontSizeHeading2: 22,
      fontSizeHeading3: 20,
      fontSizeHeading4: 16,
      fontSizeHeading5: 15,
      lineHeight: 1.6,
      fontWeightStrong: 600,

      /* ── 控件高度：与 .field / .button 的 36px 对齐 ─────────── */
      controlHeight: 36,
      controlHeightSM: 28,
      controlHeightLG: 40,
      controlHeightXS: 24,

      /* ── 阴影：只用 V7 的 shadow-1 / 2 / 3 ───────────── */
      boxShadow: dark ? '0 1px 2px rgba(0, 0, 0, 0.5)' : '0 1px 2px rgba(16, 24, 40, 0.05)',
      boxShadowSecondary: dark
        ? '0 4px 10px -2px rgba(0, 0, 0, 0.55)'
        : '0 4px 8px -2px rgba(16, 24, 40, 0.06)',
      boxShadowTertiary: dark
        ? '0 14px 30px -6px rgba(0, 0, 0, 0.6)'
        : '0 12px 28px -6px rgba(16, 24, 40, 0.12)',

      /* ── 动效：三档时长与两条曲线对齐 V7 ─────────────────── */
      motionDurationFast: '0.11s',
      motionDurationMid: '0.18s',
      motionDurationSlow: '0.3s',
      motionEaseOut: 'cubic-bezier(0.22, 1, 0.36, 1)',
      motionEaseInOut: 'cubic-bezier(0.4, 0, 0.2, 1)',

      /* ── 焦点环：3px，与 .button:focus-visible 同宽同色 ──────── */
      controlOutline: dark ? 'rgba(139, 147, 248, 0.32)' : 'rgba(79, 70, 229, 0.24)',
      controlOutlineWidth: 3,
      controlItemBgHover: hoverBg,
      controlItemBgActive: selectedBg,

      /* ── 其余：去掉 V4 wireframe 观感 ─────────────────── */
      wireframe: false
    },
    components: {
      Layout: {
        headerBg: 'transparent',
        siderBg: dark ? '#0b111c' : '#fbfcfe',
        bodyBg: 'transparent',
        footerBg: 'transparent'
      },
      Menu: {
        itemBg: 'transparent',
        subMenuItemBg: 'transparent',
        itemHeight: 38,
        itemBorderRadius: 10,
        itemMarginInline: 8,
        itemColor: dark ? '#b4c0d4' : '#47536b',
        itemHoverColor: skin.ink1,
        itemHoverBg: hoverBg,
        itemSelectedBg: selectedBg,
        itemSelectedColor: primary,
        activeBarBorderWidth: 0,
        groupTitleColor: skin.ink4
      },
      Button: {
        fontWeight: 600,
        primaryShadow: 'none',
        defaultShadow: 'none',
        dangerShadow: 'none',
        defaultColor: skin.ink2,
        defaultBorderColor: skin.border,
        defaultBg: skin.surface1,
        primaryColor: dark ? onPrimary : '#ffffff',
        paddingInline: 16
      },
      Table: {
        headerBg: skin.surfaceHead,
        headerColor: skin.ink3,
        headerSplitColor: 'transparent',
        rowHoverBg: rowHover,
        rowSelectedBg: rowSelected,
        rowSelectedHoverBg: dark ? 'rgba(139, 147, 248, 0.26)' : 'rgba(79, 70, 229, 0.09)',
        borderColor: skin.borderSoft,
        cellPaddingBlock: 12,
        cellPaddingInline: 14,
        headerBorderRadius: 0
      },
      Card: {
        headerBg: 'transparent',
        colorBorderSecondary: skin.borderSoft,
        paddingLG: 20,
        bodyPadding: 20
      },
      Input: {
        activeShadow: focusRing,
        hoverBorderColor: skin.ink4,
        activeBorderColor: primary
      },
      Select: {
        optionSelectedBg: selectedBg,
        optionSelectedColor: primary,
        optionActiveBg: hoverBg,
        hoverBorderColor: skin.ink4,
        activeBorderColor: primary
      },
      Drawer: {
        footerPaddingBlock: 12,
        footerPaddingInline: 24
      },
      Modal: {
        contentBg: skin.surface3,
        headerBg: 'transparent',
        titleColor: skin.ink1,
        footerBg: 'transparent',
        contentPadding: 24
      },
      Tooltip: {
        colorBgSpotlight: skin.highlight,
        colorTextLightSolid: '#ffffff'
      },
      Tabs: {
        itemColor: skin.ink3,
        itemSelectedColor: skin.ink1,
        itemHoverColor: skin.ink1,
        itemActiveColor: primary,
        inkBarColor: primary,
        horizontalItemPadding: '8px 0'
      },
      Pagination: {
        itemActiveBg: selectedBg,
        itemBg: 'transparent',
        itemLinkBg: 'transparent'
      },
      Tag: {
        defaultBg: skin.surface2,
        defaultColor: skin.ink3
      },
      Message: {
        contentBg: skin.surface3
      },
      Notification: {
        colorBgElevated: skin.surface3
      },
      Progress: {
        defaultColor: primary,
        remainingColor: dark ? 'rgba(148, 163, 184, 0.14)' : 'rgba(16, 24, 40, 0.07)'
      },
      Descriptions: {
        labelBg: skin.surface2,
        titleColor: skin.ink1
      },
      Form: {
        labelColor: skin.ink3,
        itemMarginBottom: 16
      },
      Divider: {
        colorSplit: skin.borderSoft,
        textPaddingInline: 12
      },
      Switch: {
        handleBg: skin.surface1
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
