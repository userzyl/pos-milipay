import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { describe, expect, it } from 'vitest'

/**
 * 路由动态导入完整性（防止"类型绿、页面白屏"）。
 *
 * 背景：`app-config.ts` 用 `import('@/views/xxx.vue')` 懒加载页面。
 * 当被引用的文件不存在时，**`vue-tsc --noEmit` 不会报错**
 * （`@/views/*` 是通配别名，无法静态解析），构建也能通过，
 * 但运行时点击该菜单会白屏。实测踩过一次：`AllocationView` 引用了
 * 三个不存在的 Panel，页面直接空。
 *
 * 因此这里做机器可判的兜底：逐个解析四端 `app-config.ts` 里的
 * 动态导入路径，文件不存在即失败。
 */
const HERE = dirname(fileURLToPath(import.meta.url))
// HERE = packages/access/src → 上溯 3 级到 pay-web 根，再进 apps
const APPS_ROOT = resolve(HERE, '../../../apps')

const ENDS = ['op', 'sp', 'mch', 'dm'] as const

interface Missing {
  readonly end: string
  readonly specifier: string
  readonly expected: string
}

function collectMissing(end: string): Missing[] {
  const configPath = resolve(APPS_ROOT, end, 'src/app-config.ts')
  if (!existsSync(configPath)) return []
  const source = readFileSync(configPath, 'utf8')
  const missing: Missing[] = []
  const pattern = /import\('@\/([^']+)'\)/g
  let match = pattern.exec(source)
  while (match) {
    const specifier = match[1] ?? ''
    const expected = resolve(APPS_ROOT, end, 'src', specifier)
    if (!existsSync(expected)) {
      missing.push({ end, specifier, expected })
    }
    match = pattern.exec(source)
  }
  return missing
}

describe('路由懒加载完整性', () => {
  it('四端 app-config 里的每个 import() 目标都必须真实存在', () => {
    const all = ENDS.flatMap((end) => collectMissing(end))
    // 失败时把缺失文件列出来，便于直接定位；不打印绝对路径以外的东西。
    const report = all.map((item) => `${item.end}: @/${item.specifier}`).join('\n')
    expect(all, `以下懒加载目标不存在，会导致运行时白屏：\n${report}`).toEqual([])
  })

  it('每端至少注册了一个真实页面组件（防空配置）', () => {
    for (const end of ENDS) {
      const configPath = resolve(APPS_ROOT, end, 'src/app-config.ts')
      const source = readFileSync(configPath, 'utf8')
      const count = (source.match(/import\('@\/[^']+'\)/g) ?? []).length
      expect(count, `${end} 端没有任何页面懒加载`).toBeGreaterThan(0)
    }
  })

  it('菜单不出现收银台 / 已归档页路径（不可用即不显示，§18.2 L3515）', () => {
    // 收银台 5 页与 P-MC-16 已 archived：既无路由也不得出现在任何端的菜单里。
    // 用静态源码扫描避免把 app-config 的 @/views 导入拖进 vitest 解析。
    const forbidden = ['/cashier/', '/mch/selfcheck']
    for (const end of ENDS) {
      const configPath = resolve(APPS_ROOT, end, 'src/app-config.ts')
      const source = readFileSync(configPath, 'utf8')
      // 只看 menu 段：routes 段由 page-registry 的 archived 断言覆盖。
      const menuBlock = source.slice(
        source.indexOf('menu: ['),
        source.indexOf('routes: ')
      )
      for (const path of forbidden) {
        expect(menuBlock, `${end} 端菜单不应包含归档路径 ${path}`).not.toContain(path)
      }
    }
  })
})
