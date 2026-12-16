/**
 * 清理批量接入字典时插入的"死分支"。
 *
 * ## 问题
 *
 * 上一轮为了清零英文，用一个脚本给所有视图文件的 `#bodyCell` 插入了
 * **全部 30+ 个字典分支**（`v-else-if="column.key === 'channel_type'"` 等），
 * 但每个页面只有自己那几列。结果是每个页面带着 20+ 个永远不会命中的分支 ——
 * 功能上无害（不命中就是不渲染），但：
 *   - 模板从 60 行涨到 300 行，看不出这个页面到底渲染什么
 *   - 后续改分支要在一堆无关代码里找
 *
 * ## 做法
 *
 * 读页面自己的 `columns` 定义（`key: 'xxx'`），模板里出现的
 * `column.key === 'yyy'` 若 yyy 不在该页 columns 里，就是死分支，删掉。
 *
 * ## 保守原则
 *
 * - 只删 `v-else-if="column.key === 'X'"` 形态（批量脚本插入的就是这个形态）
 * - 若该分支的 X 恰好是页面动态列（`:columns` 来自子组件），不删（无法静态判断）
 * - 删之前打印每个文件删了几条，便于复核
 */
import { readFileSync, writeFileSync, globSync } from 'node:fs'

const files = globSync('apps/op/src/views/**/*.vue')
let totalRemoved = 0
const report = []

for (const file of files) {
  const source = readFileSync(file, 'utf8')
  if (!source.includes('column.key ===')) continue
  const scriptEnd = source.indexOf('</script>')
  if (scriptEnd < 0) continue
  const script = source.slice(0, scriptEnd)
  const template = source.slice(scriptEnd)

  // 该页 columns 的 key 集合
  const keys = new Set()
  for (const m of script.matchAll(/key:\s*'([a-z_0-9]+)'/g)) keys.add(m[1])
  // 表格列可能来自导入的常量（xxxColumns），此时拿不到 key
  const foreignColumns = /:columns="[A-Z_]+"/.test(template)
  if (foreignColumns) {
    report.push(`${file}  跳过（:columns 来自外部常量，静态判断不了）`)
    continue
  }

  /*
   * 逐个删掉"key 不在本页 columns 里"的 v-else-if 分支。
   *
   * 分支形态（批量脚本产物）有两种：
   *   <PayStatusTag\n  v-else-if="column.key === 'x'"\n  ... />\n
   *   <DictText\n  v-else-if="column.key === 'x'"\n  ... />\n
   * 用正则匹配到 `/>` 结束（自闭合标签，无嵌套）。
   */
  let removed = 0
  const branchRe =
    /[ \t]*<(PayStatusTag|DictText)\s*\r?\n?\s*v-else-if="column\.key === '([a-z_0-9]+)'"[\s\S]*?\/>\r?\n/g
  let out = template.replace(branchRe, (whole, _tag, key) => {
    if (keys.has(key)) return whole
    removed += 1
    return ''
  })

  /*
   * 删完可能剩下第一个分支是 `v-else-if` 而前面没有 `v-if`。
   * 这种情况把第一个 branch 改成 `v-if`（否则 Vue 模板编译报错）。
   */
  if (removed > 0) {
    // 找到 bodyCell 内第一个分支
    out = out.replace(
      /(<template #bodyCell="\{[^}]+\}">\s*\n)(\s*)<(PayStatusTag|DictText|span)\s+v-else-if="/,
      '$1$2<$3 v-if="'
    )
  }

  if (removed > 0) {
    writeFileSync(file, script + out)
    totalRemoved += removed
    report.push(`${file}  删除 ${removed} 个死分支（本页 ${keys.size} 列）`)
  }
}

console.log(`共删除 ${totalRemoved} 个死分支`)
for (const line of report) console.log('  ' + line)
