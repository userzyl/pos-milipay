/**
 * 把菜单树里所有 `kind: 'tab'`（`?tab=` 共享同一 URL）的子入口，
 * 重命名为**独立路由 path**，生成"页面重构后的目标路由清单"。
 *
 * 为什么要有这一步：`?tab=xxx` 意味着 5 个功能共用一个 URL、一个组件文件、
 * 靠 state 切换——这正是用户指出的"旧页面逻辑"。仅把 state 挪到 query 不算重构。
 * 本脚本输出目标状态：一功能一 path 一文件一路由。
 */
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'

const TREE = 'D:/Projects/pos-milipay/docs/ux/menu-tree-v7.json'
const OUT = 'D:/Projects/pos-milipay/docs/refactor-v7/04-目标路由清单.json'

const tree = JSON.parse(readFileSync(TREE, 'utf8'))

/**
 * `?tab=` 子入口 → 独立 path 的映射。
 * 命名规则：把父 path 的末段替换为该 tab 的语义段，保持模块前缀不变。
 * 例：`/admin/channel/channels` + `capability` → `/admin/channel/capability`
 * 为什么不写成 `/admin/channel/channels/capability`：后者会让人以为 capability 是
 * 「单条渠道」的子资源；实际它与渠道列表同级，是同一模块的另一个功能页。
 */
const TAB_PATHS = {
  '/admin/channel/channels?tab=capability': '/admin/channel/capability',
  '/admin/channel/channels?tab=category': '/admin/channel/category',
  '/admin/channel/channels?tab=status-map': '/admin/channel/status-map',
  '/admin/channel/channels?tab=maintain-window': '/admin/channel/maintain-window',
  '/admin/mch?tab=applyments': '/admin/mch/applyments',
  '/admin/route/rules?tab=weights': '/admin/route/weights',
  '/admin/route/rules?tab=degrades': '/admin/route/degrades',
  '/admin/route/rules?tab=decision': '/admin/route/decisions',
  '/admin/trade/orders?tab=abnormal': '/admin/trade/abnormal',
  '/admin/finance/payouts?tab=account': '/admin/finance/accounts',
  '/admin/risk/rules?tab=lists': '/admin/risk/lists',
  '/admin/risk/rules?tab=inspections': '/admin/risk/inspections',
  '/admin/risk/rules?tab=dispositions': '/admin/risk/dispositions',
  '/admin/risk/rules?tab=holds': '/admin/risk/holds',
  '/admin/govern?tab=roles': '/admin/govern/roles',
  '/admin/govern?tab=approvals': '/admin/govern/approvals',
  '/admin/govern?tab=act-as': '/admin/govern/act-as',
  '/admin/govern?tab=config': '/admin/govern/config',
  '/admin/govern?tab=alerts': '/admin/govern/alerts',
  '/partner/agents?tab=promoters': '/partner/promoters'
}

/** 独立页面对应的组件文件路径（相对 apps/<end>/src/views）。 */
const toViewFile = (path) => {
  const rel = path.replace(/^\/(admin|partner|mch|dm)\//, '')
  const [mod, ...rest] = rel.split('/')
  const leaf = rest.length ? rest.join('-') : mod
  const pascal = (s) =>
    s
      .split(/[-_]/)
      .filter(Boolean)
      .map((w) => w[0].toUpperCase() + w.slice(1))
      .join('')
  return `views/${mod}/${pascal(leaf)}View.vue`
}

const result = { generatedAt: new Date().toISOString(), ends: {} }

for (const end of tree.ends) {
  const flat = []
  const walk = (items, trail) => {
    for (const item of items) {
      const nextTrail = [...trail, item.label]
      if (item.path) {
        const original = item.path
        const isTab = item.kind === 'tab' || original.includes('?tab=')
        const targetPath = isTab ? TAB_PATHS[original] || original : original
        flat.push({
          level: nextTrail.length,
          breadcrumb: nextTrail,
          label: item.label,
          originalPath: original,
          path: targetPath,
          wasTab: isTab,
          pageId: item.pageId,
          permission: item.permission,
          viewFile: toViewFile(targetPath),
          // 权限码沿用原页面（tab 子入口本就有独立权限码，见 menu-tree 注释）
          keepPermission: item.permission
        })
      }
      if (item.children) walk(item.children, nextTrail)
    }
  }
  for (const section of end.sections) walk(section.items, [section.label])
  const dupes = flat.map((f) => f.path).filter((p, i, a) => a.indexOf(p) !== i)
  result.ends[end.end] = {
    total: flat.length,
    independent: flat.length,
    stillTabs: flat.filter((f) => f.path.includes('?tab=')).length,
    duplicatePaths: [...new Set(dupes)],
    leaves: flat
  }
}

mkdirSync('D:/Projects/pos-milipay/docs/refactor-v7', { recursive: true })
writeFileSync(OUT, `${JSON.stringify(result, null, 2)}\n`)

console.log('=== 目标路由清单 ===')
for (const [end, r] of Object.entries(result.ends)) {
  console.log(
    `${end}: 总 ${r.total} 个独立页面 / 残留 ?tab= ${r.stillTabs} / 重复 path ${r.duplicatePaths.length}`
  )
  if (r.duplicatePaths.length) console.log('   重复:', r.duplicatePaths)
}
console.log(`\n写入 ${OUT}`)
const op = result.ends.op
console.log('\nop 前 12 条示例：')
for (const l of op.leaves.slice(0, 12)) {
  console.log(`  L${l.level} ${l.path}  ←  ${l.breadcrumb.join(' / ')}${l.wasTab ? '  [原 ?tab=]' : ''}`)
}
