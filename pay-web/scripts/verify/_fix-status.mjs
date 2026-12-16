/**
 * 批量改造：给表格的「状态类列」挂 `PayStatusTag`（字典解析成中文胶囊）。
 *
 * 用法：node scripts/verify/_fix-status.mjs
 *
 * ## 判定规则（宁可少改，不可乱改）
 *
 * 只处理 `<span v-else>{{ displayValue(record[column.key]) }}</span>` 这种
 * **明确的兜底分支**，在它前面插入状态分支。这样：
 *   - 不会碰已经有专门渲染的列（日期、布尔、金额等）
 *   - 未登记的列仍走 displayValue（至少不会出现 undefined）
 *
 * 字典选择：列名 → 字典。没登记的列名用 `kind`（状态机字典），
 * 因为它们的语义是"业务状态"（payment/settlement/…）。
 */
import { readFileSync, writeFileSync, globSync } from 'node:fs'

/** 列名 → `dict` prop（业务字典）。值缺失表示用状态机 `kind`。 */
const DICT_BY_COLUMN = {
  channel_status: 'channelStatus',
  source_status: 'sourceStatus',
  diff_status: 'reconDiffStatus',
  approval_status: 'approvalStatus',
  job_status: 'jobRunStatus',
  run_status: 'jobRunStatus',
  tenant_status: 'tenantStage',
  status: 'enableStatus',
  state: 'enableStatus'
}

/** 列名 → `kind` prop（状态机字典，当 `dict` 未命中时用）。 */
const KIND_BY_COLUMN = {
  pay_status: 'payment',
  payment_status: 'payment',
  refund_status: 'refund',
  settle_status: 'settlement',
  settlement_status: 'settlement',
  payout_status: 'payout',
  split_status: 'split',
  invoice_status: 'invoice',
  deposit_status: 'deposit',
  applyment_status: 'applyment',
  account_status: 'account'
}

const FALLBACK = `<span v-else>{{ displayValue(record[column.key]) }}</span>`

const files = globSync('apps/op/src/views/**/*.vue')
const touched = []

for (const file of files) {
  let s = readFileSync(file, 'utf8')
  if (!s.includes(FALLBACK)) continue

  const columns = [
    ...Object.keys(DICT_BY_COLUMN).map((key) => ({ key, dict: DICT_BY_COLUMN[key] })),
    ...Object.keys(KIND_BY_COLUMN).map((key) => ({ key, kind: KIND_BY_COLUMN[key] }))
  ]

  /*
   * 生成一份分支链：按列名匹配。
   * 顺序无关（列名互斥），但用 `v-else-if` 串起来以保持与既有分支同一层级。
   */
  const branches = columns
    .map(({ key, dict, kind }) => {
      const attrs = dict
        ? `dict="${dict}"`
        : `kind="${kind}"`
      return `        <PayStatusTag
          v-else-if="column.key === '${key}'"
          ${attrs}
          :code="String(record[${JSON.stringify(key)}] ?? '')"
        />`
    })
    .join('\n')

  s = s.replace(FALLBACK, `${branches}\n        ${FALLBACK}`)

  // 补 import（PayStatusTag）
  if (!/import\s*\{[^}]*PayStatusTag[^}]*\}\s*from\s*'@pos-web\/ui'/.test(s)) {
    if (/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/ui'/.test(s)) {
      s = s.replace(/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/ui'/, (m, names) => {
        return `import {${names.trimEnd()}, PayStatusTag } from '@pos-web/ui'`
      })
    } else {
      s = s.replace(
        /(<script setup lang="ts">\n)/,
        `$1import { PayStatusTag } from '@pos-web/ui'\n`
      )
    }
  }

  writeFileSync(file, s)
  touched.push(file.replace('apps/op/src/views/', ''))
}

console.log(`挂了状态字典的文件 ${touched.length} 个：`)
for (const t of touched) console.log('  ' + t)
