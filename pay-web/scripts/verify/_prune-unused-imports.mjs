/**
 * 清理死分支后遗留的未使用导入（DictText / PayStatusTag）。
 * 判定：模板里不再出现 `<DictText` / `<PayStatusTag`，就从 @pos-web/ui 的导入里摘掉。
 */
import { readFileSync, writeFileSync, globSync } from 'node:fs'

const files = globSync('apps/op/src/views/**/*.vue')
let touched = 0
for (const file of files) {
  const src = readFileSync(file, 'utf8')
  const scriptEnd = src.indexOf('</script>')
  if (scriptEnd < 0) continue
  const script = src.slice(0, scriptEnd)
  const template = src.slice(scriptEnd)

  let out = src
  let changed = false

  for (const name of ['DictText', 'PayStatusTag']) {
    if (template.includes('<' + name)) continue
    // 从 import { ... } from '@pos-web/ui' 里摘掉
    const re = new RegExp("(import\\s*\\{[\\s\\S]*?)\\b" + name + "\\b\\s*,?\\s*([\\s\\S]*?\\}\\s*from\\s*'@pos-web/ui')")
    if (!re.test(out)) continue
    const next = out.replace(re, (whole, before, after) => {
      const cleaned = (before.replace(/,(\s*)$/, '$1') + after).replace(/,\s*,/g, ',')
      return cleaned
    })
    if (next !== out) {
      out = next
      changed = true
    }
  }

  if (changed) {
    writeFileSync(file, out)
    touched += 1
  }
}
console.log('清理未使用导入', touched, '个文件')
