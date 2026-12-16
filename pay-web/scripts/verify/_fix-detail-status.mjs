/**
 * 批量改造：详情面板里的状态值（`{ label: '状态', value: value.status }`）。
 *
 * ## 为什么单独处理这一类
 *
 * 表格走 `bodyCell` 插槽，详情面板走 `PayDetailItem` 数据。
 * 前者是模板，后者是 computed 数组 —— 结构不同，不能一次正则通吃。
 * 详情面板若直接塞 `value.status`，弹窗里就会显示 `ENABLED`
 * （用户截图 #3「风控规则详情」正是这类）。
 *
 * 做法：把 `value.status` 这类表达包成 `statusLabel(kind, code)` 调用，
 * 由 `resolveStatus` 决定中文；未命中仍原样返回（并可在 UI 上标注原始码）。
 */
import { readFileSync, writeFileSync, globSync } from 'node:fs'

/** 标签名（中文）→ 字典 kind。用于推断该用哪本状态字典。 */
const KIND_BY_LABEL = {
  状态: null, // 由文件级 hint 决定
  支付状态: 'payment',
  退款状态: 'refund',
  结算状态: 'settlement',
  划付状态: 'payout',
  审批状态: 'approval',
  渠道状态: 'channel',
  号源状态: 'source',
  任务状态: 'jobRunStatus',
  租户状态: 'tenantStage',
  差异状态: 'reconDiffStatus',
  分账状态: 'split',
  发票状态: 'invoice',
  保证金状态: 'deposit'
}

/** 文件名关键词 → 默认状态 kind（用于「状态」这个泛标签）。 */
const KIND_BY_FILE = [
  [/RiskRule/, 'riskRule'],
  [/RouteRule/, 'routeRule'],
  [/RouteWeight|RouteDegrade/, 'source'],
  [/ServiceProvider/, 'serviceProvider'],
  [/Channel(?!.*Source)/, 'channel'],
  [/Source/, 'source'],
  [/Settle/, 'settlement'],
  [/Payout/, 'payout'],
  [/Recon/, 'reconDiff'],
  [/Approval/, 'approval'],
  [/Tenant/, 'tenant'],
  [/App/, 'app'],
  [/Account/, 'account'],
  [/Applyment/, 'applyment'],
  [/Merchant|Mch/, 'merchant'],
  [/Job/, 'jobRunStatus'],
  [/Invoice/, 'invoice'],
  [/Deposit/, 'deposit'],
  [/Split|Profit/, 'split']
]

const files = globSync('apps/op/src/views/**/*.vue')
const touched = []

for (const file of files) {
  let s = readFileSync(file, 'utf8')
  const before = s

  // 只处理「详情项里状态字段原样透传」这一种形态
  const re = /\{ label: '([^']*状态[^']*)', value: ([A-Za-z_$][\w$.?]*(?:\[[^\]]+\])?)\.(status|state) \}/g

  const defaultKind = KIND_BY_FILE.find(([pattern]) => pattern.test(file))?.[1] ?? 'account'

  s = s.replace(re, (match, label, owner, field) => {
    const kind = KIND_BY_LABEL[label] ?? defaultKind
    return `{ label: '${label}', value: statusLabel('${kind}', ${owner}.${field}) }`
  })

  if (s === before) continue

  // 补 import
  if (!/\bstatusLabel\b/.test(s.split('</script>')[0])) {
    // 不该发生（上面刚插进去），保险
  }
  const scriptEnd = s.indexOf('</script>')
  const script = s.slice(0, scriptEnd)
  if (!/statusLabel/.test(script) || /import[^\n]*statusLabel/.test(script)) {
    writeFileSync(file, s)
    touched.push(file)
    continue
  }
  if (/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/shared'/.test(script)) {
    s = s.replace(/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/shared'/, (m, names) => {
      if (names.includes('statusLabel')) return m
      return `import {${names.trimEnd()}, statusLabel } from '@pos-web/shared'`
    })
  } else {
    s = s.replace(/(<script setup lang="ts">\n)/, `$1import { statusLabel } from '@pos-web/shared'\n`)
  }

  writeFileSync(file, s)
  touched.push(file)
}

console.log(`详情面板状态改造 ${touched.length} 个：`)
for (const t of touched) console.log('  ' + t.replace('apps/op/src/views/', ''))
