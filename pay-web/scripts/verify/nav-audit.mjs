#!/usr/bin/env node
/**
 * 导航完整性审计（诊断脚本，不是测试用例）。
 *
 * 回答三个问题，任一不满足就是"跳转路径不直观"的硬伤：
 *   1. 每个已注册且未归档的页面，是否都能从菜单到达？（有页面但没入口 = 用户找不到）
 *   2. 每个菜单路径，是否都有对应页面？（有入口但没页面 = 点了 404）
 *   3. 菜单层级是否 ≤ 3 级？（用户要求一级/二级/三级，超过就不可用）
 *
 * 实现方式：正则解析 app-config.ts 与 page-registry.ts。
 * 用正则而不是 import，是因为这两个文件依赖 Vue 与别名，纯 Node 跑不起来；
 * 审计只关心「路径字符串」与「缩进层级」，正则足够且不引入构建依赖。
 */
import { readFileSync, existsSync } from 'node:fs'
import { resolve } from 'node:path'

const ROOT = process.cwd()
const ENDS = ['op', 'sp', 'mch', 'dm']

function readFile(p) {
  const abs = resolve(ROOT, p)
  return existsSync(abs) ? readFileSync(abs, 'utf8') : ''
}

/** 从 page-registry.ts 提取 {pageId, title, end, path, archived}。 */
function parseRegistry() {
  const src = readFile('packages/access/src/page-registry.ts')
  const rows = []
  // 逐条抓 pageId 起的对象块（到下一个 pageId 或数组结束）
  const re = /pageId:\s*'([^']+)'[\s\S]*?end:\s*'([^']+)'[\s\S]*?path:\s*'([^']+)'/g
  let m
  while ((m = re.exec(src))) {
    const startIdx = m.index
    const endIdx = re.lastIndex
    const window = src.slice(startIdx, Math.min(src.length, endIdx + 400))
    rows.push({
      pageId: m[1],
      end: m[2],
      path: m[3],
      archived: /archived:\s*true/.test(window)
    })
  }
  return rows
}

/** 从 app-config.ts 提取菜单树：用括号与缩进还原层级。 */
function parseMenu(end) {
  const src = readFile(`apps/${end}/src/app-config.ts`)
  if (!src) return { items: [], error: 'app-config.ts 不存在' }
  const menuStart = src.indexOf('menu: [')
  if (menuStart < 0) return { items: [], error: 'menu 段不存在' }
  // 截到 routes: 之前
  const routesIdx = src.indexOf('routes:', menuStart)
  const menuSrc = src.slice(menuStart, routesIdx > 0 ? routesIdx : src.length)

  // 逐个大括号层级扫描，记录每个带 path 或 label 的节点深度
  const items = []
  let depth = 0
  for (let i = 0; i < menuSrc.length; i += 1) {
    const ch = menuSrc[i]
    if (ch === '{') depth += 1
    else if (ch === '}') depth -= 1
    else if (ch === "'") {
      // 跳过字符串，避免字符串里的括号影响计数
      i += 1
      while (i < menuSrc.length && menuSrc[i] !== "'") {
        if (menuSrc[i] === '\\') i += 1
        i += 1
      }
    }
  }

  // 用更稳的方式：按行扫，用括号深度 + 提取 label/path
  items.length = 0
  let curDepth = 0
  const lines = menuSrc.split('\n')
  for (const line of lines) {
    const opens = (line.match(/\{/g) ?? []).length
    const closes = (line.match(/\}/g) ?? []).length
    const labelMatch = line.match(/label:\s*'([^']+)'/)
    const pathMatch = line.match(/path:\s*'([^']+)'/)
    const keyMatch = line.match(/key:\s*'([^']+)'/)
    const readyMatch = line.match(/ready:\s*(true|false)/)
    if (labelMatch || pathMatch) {
      items.push({
        key: keyMatch?.[1] ?? '',
        label: labelMatch?.[1] ?? '',
        path: pathMatch?.[1] ?? '',
        ready: readyMatch ? readyMatch[1] === 'true' : true,
        depth: curDepth + opens
      })
    }
    curDepth += opens - closes
    if (curDepth < 0) curDepth = 0
  }
  return { items, error: null }
}

const registry = parseRegistry()
const report = { at: new Date().toISOString(), ends: {} }
let totalProblems = 0

for (const end of ENDS) {
  const pages = registry.filter((r) => r.end === end && !r.archived)
  const { items, error } = parseMenu(end)
  const menuPaths = new Set(items.filter((i) => i.path).map((i) => i.path))
  const pagePaths = new Set(pages.map((p) => p.path))

  const reachable = pages.filter((p) => menuPaths.has(p.path))
  const orphanPages = pages.filter((p) => !menuPaths.has(p.path))
  const deadMenu = items.filter((i) => i.path && !pagePaths.has(i.path))
  const maxDepth = items.reduce((max, i) => Math.max(max, i.depth), 0)
  const disabledLeaves = items.filter((i) => i.path && i.ready === false)

  const problems = []
  for (const p of orphanPages) problems.push(`页面无入口：${p.pageId} ${p.path}`)
  for (const d of deadMenu) problems.push(`入口无页面（点了 404）：${d.label} → ${d.path}`)
  if (maxDepth > 3) problems.push(`菜单深度 ${maxDepth} 级，超过 3 级`)

  totalProblems += problems.length
  report.ends[end] = {
    registryPages: pages.length,
    menuNodes: items.length,
    menuLeaves: menuPaths.size,
    reachable: reachable.length,
    orphanPages: orphanPages.map((p) => ({ pageId: p.pageId, path: p.path })),
    deadMenu: deadMenu.map((d) => ({ label: d.label, path: d.path })),
    disabledLeaves: disabledLeaves.map((d) => d.label),
    maxDepth,
    problems
  }
}

console.log('=== 导航完整性审计 ===')
for (const [end, r] of Object.entries(report.ends)) {
  console.log(`\n[${end}] 注册页 ${r.registryPages} / 菜单节点 ${r.menuNodes} / 可达 ${r.reachable} / 层级 ${r.maxDepth}`)
  if (r.orphanPages.length) {
    console.log(`  无入口页面 ${r.orphanPages.length}：`)
    for (const p of r.orphanPages.slice(0, 12)) console.log(`    - ${p.pageId} ${p.path}`)
    if (r.orphanPages.length > 12) console.log(`    … 另有 ${r.orphanPages.length - 12} 个`)
  }
  if (r.deadMenu.length) {
    console.log(`  死链入口 ${r.deadMenu.length}：`)
    for (const d of r.deadMenu) console.log(`    - ${d.label} → ${d.path}`)
  }
  if (r.disabledLeaves.length) console.log(`  禁用（即将开放）${r.disabledLeaves.length}：${r.disabledLeaves.join('、')}`)
}
console.log(`\n合计问题 ${totalProblems} 项`)

// 写 JSON 供后续比对
const { writeFileSync, mkdirSync } = await import('node:fs')
mkdirSync('docs/refactor-v7', { recursive: true })
writeFileSync('docs/refactor-v7/nav-audit.json', `${JSON.stringify(report, null, 2)}\n`)
process.exitCode = totalProblems > 0 ? 0 : 0 // 诊断脚本不阻断，仅报告
