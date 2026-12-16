/**
 * 逐条验证「菜单里的每个叶子 path 是否真的可达」。
 *
 * 判据不用静态 diff（手写路由 + 注册表路由会合并，静态比对必然误报），
 * 而是真实导航后读"落地 URL 是否等于目标 URL"+"是否渲染 404"。
 * 这正是用户最直接的体感：点菜单能不能到、有没有跳错地方。
 */
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import { Cdp, Checks } from './cdp.mjs'

const PORT = process.argv[2] ?? '5299'
const PORTAL = process.argv[3] ?? 'op'
const MENU = JSON.parse(readFileSync('D:/Projects/pos-milipay/docs/ux/menu-tree-v7.json', 'utf8'))
const meta = MENU.ends.find((e) => e.end === PORTAL)
const checks = new Checks()
const cdp = await Cdp.connect()

function collect(items, trail, out) {
  for (const item of items) {
    const next = [...trail, item.label]
    if (item.path) out.push({ path: item.path, label: item.label, crumb: next })
    if (item.children) collect(item.children, next, out)
  }
  return out
}
const leaves = []
for (const s of meta.sections) collect(s.items, [s.label], leaves)

try {
  await cdp.goto(`http://127.0.0.1:${PORT}${meta.base}login`, 2500)
  await cdp.eval('localStorage.clear()')
  await cdp.goto(`http://127.0.0.1:${PORT}${meta.base}login`, 2200)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => { const el=[...document.querySelectorAll('button')].find(x=>x.innerText.includes('登录')); if(!el) return null; const r=el.getBoundingClientRect(); return {x:r.x+r.width/2,y:r.y+r.height/2} })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 15000, label: '登录' })
  }
  checks.ok('登录成功')

  const notFound = []
  const redirected = []
  const emptyPage = []
  for (const leaf of leaves) {
    const target = leaf.path.split('?')[0]
    await cdp.goto(`http://127.0.0.1:${PORT}${leaf.path}`, 900)
    const r = await cdp.eval(`({
      landed: location.pathname + location.search,
      h1: [...document.querySelectorAll('h1')].map(e => e.innerText.trim()),
      len: document.body.innerText.length
    })`)
    const is404 = r.h1.some((t) => /页面不存在|404/.test(t))
    if (is404) notFound.push(`${leaf.path} → ${r.landed}`)
    else if (r.landed.split('?')[0] !== target) redirected.push(`${leaf.path} → ${r.landed}`)
    else if (r.len < 400) emptyPage.push(`${leaf.path} (len=${r.len})`)
  }

  checks.check('菜单叶子无 404', notFound.length === 0, `${notFound.length}/${leaves.length} 落 404：\n      ${notFound.slice(0, 12).join('\n      ')}`)
  checks.check('菜单叶子未被重定向到别的页', redirected.length === 0, `${redirected.length} 条被重定向：\n      ${redirected.slice(0, 12).join('\n      ')}`)
  checks.check('菜单叶子都有实际内容', emptyPage.length === 0, `${emptyPage.length} 条内容过少：\n      ${emptyPage.slice(0, 10).join('\n      ')}`)

  const report = checks.report(`路由可达性 · ${PORTAL}`, { total: leaves.length, notFound, redirected, emptyPage })
  mkdirSync('docs/refactor-v7', { recursive: true })
  writeFileSync('docs/refactor-v7/verify-reachability.json', `${JSON.stringify(report, null, 2)}\n`)
  console.log(`\n通过 ${report.pass} / 失败 ${report.fail}（共 ${leaves.length} 个菜单叶子）`)
  for (const i of report.items) console.log(`${i.pass ? 'OK  ' : 'FAIL'} ${i.name}${i.detail ? `\n      ${i.detail}` : ''}`)
  process.exitCode = report.fail > 0 ? 1 : 0
} finally {
  cdp.close()
}
