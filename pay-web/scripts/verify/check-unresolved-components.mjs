/**
 * 静态检查：模板里用到的大驼峰组件名，必须在 `<script>` 里被 import 或定义。
 *
 * 用法：node scripts/verify/check-unresolved-components.mjs
 *
 * ## 为什么要有这个检查（而不是只依赖结构门禁的 E 项）
 *
 * Vue 对**未导入的 PascalCase 标签**不报错，而是降级成 `<payqueryform>` 这种未知元素
 * 渲染到 DOM。页面"看起来有内容"，但插槽、事件、样式全部失效 —— 这是最难发现的一类问题：
 * 运行时无异常、编译也不报错（`vue-tsc` 看不出），只有真的点一下才会发现"点了没反应"。
 *
 * 结构门禁 E 项是**运行时兜底**（扫 DOM 找未解析标签），能抓到但代价高、跑得慢。
 * 这个静态检查在写代码时就能拦：`npm run check:components`。
 *
 * ## 判定规则（宁可漏报，不可误报）
 *
 * 只检查**已知的项目组件前缀**：`Pay*` / `Crud*` / `Form*` / `Dict*`。
 * 不检查全部大驼峰，因为：
 *   - `<component :is="...">` / 动态组件会误报
 *   - 第三方图标名、HTML 实体等会误报
 * 四个前缀覆盖了本仓库全部自研组件（见 packages/ui/src/index.ts 的导出）。
 */
import { readFileSync, globSync } from 'node:fs'

const PREFIX = /^(Pay|Crud|Form|Dict)[A-Z]/

function isImported(script, name) {
  // 形式 1: import { X, Y as Z } from '...'
  // 形式 2: import X from '...'
  // 形式 3: const X = defineAsyncComponent(...) / const X = computed(...)
  return (
    new RegExp(`\\b${name}\\b`).test(script) // 名字在 script 里出现过就算已解析
  )
}

const files = globSync('apps/op/src/views/**/*.vue')
const problems = []

for (const file of files) {
  const source = readFileSync(file, 'utf8')
  const scriptEnd = source.indexOf('</script>')
  if (scriptEnd < 0) continue
  const script = source.slice(0, scriptEnd)
  const template = source.slice(scriptEnd)

  // 只看模板里的标签名（<Name 或 <Name ... 或 <Name>）
  const tagRe = /<([A-Z][A-Za-z0-9]*)/g
  const used = new Set()
  let m
  while ((m = tagRe.exec(template)) !== null) {
    const name = m[1]
    if (name && PREFIX.test(name)) used.add(name)
  }

  for (const name of used) {
    if (!isImported(script, name)) {
      const line = source.slice(0, source.indexOf(`<${name}`)).split('\n').length
      problems.push(`${file}:${line}  <${name}> 未导入`)
    }
  }
}

if (problems.length === 0) {
  console.log(`OK 所有模板组件都已导入（扫描 ${files.length} 个 .vue）`)
  process.exit(0)
}

console.log(`发现未导入的组件 ${problems.length} 处：`)
for (const p of problems) console.log('  ' + p)
process.exit(1)
