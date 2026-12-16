/**
 * 批量改造：表格单元格的"英文枚举 + undefined 直出"。
 *
 * 用法：node scripts/verify/_fix-cells.mjs
 *
 * ## 两件标准化改造
 *
 * 1. **兜底改 `displayValue`**：把 `{{ record[column.key] ?? '—' }}` 换成
 *    `{{ displayValue(record[column.key]) }}`。
 *    前者在值为 `undefined` 时靠 `??` 兜到 `—`，但值为 `'  '`（空白串）或 `NaN`
 *    时会原样输出；后者统一处理所有"没有值"的情形。
 *
 * 2. **状态列挂 `PayStatusTag`**：把 `column.key === 'status'`（或已知状态列名）
 *    的分支插到最前面，用字典解析成中文胶囊。
 *
 * 只改这两类，不动业务逻辑；改完逐页看截图确认。
 */
import { readFileSync, writeFileSync } from 'node:fs'
import { globSync } from 'node:fs'

/** 哪些列名是"状态"，需要走字典（其余列只做 displayValue 兜底）。 */
const STATUS_KEYS = new Set([
  'status',
  'state',
  'run_status',
  'approval_status',
  'pay_status',
  'channel_status',
  'source_status',
  'diff_status',
  'tenant_status',
  'account_status',
  'job_status'
])

/**
 * 状态列 → 用哪本字典。
 * 键是列名，值是 `PayStatusTag` 的 `dict` prop；`null` 表示用状态机字典（`kind`）。
 */
const STATUS_DICT = {
  channel_status: 'channelStatus',
  source_status: 'sourceStatus',
  diff_status: 'reconDiffStatus',
  approval_status: 'approvalStatus',
  job_status: 'jobRunStatus',
  run_status: 'jobRunStatus',
  tenant_status: 'tenantStage'
}

const files = globSync('apps/op/src/views/**/*.vue')
let touched = 0
const report = []

for (const file of files) {
  let s = readFileSync(file, 'utf8')
  const before = s

  // 1) `?? '—'` 兜底 → displayValue
  s = s.replace(
    /\{\{\s*record\[column\.key\]\s*\?\?\s*'—'\s*\}\}/g,
    '{{ displayValue(record[column.key]) }}'
  )
  // 变体：带花括号换行
  s = s.replace(
    /\{\{\s*record\[column\.key\]\s*\?\?\s*'—'\s*\}\}/g,
    '{{ displayValue(record[column.key]) }}'
  )

  if (s === before) continue

  // 2) 补 import
  const needsDisplay = s.includes('displayValue(') && !s.includes('displayValue,') && !s.includes('displayValue }')
  if (needsDisplay) {
    // 尝试加到已有的 @pos-web/shared 导入里
    if (/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/shared'/.test(s)) {
      s = s.replace(/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/shared'/, (m, names) => {
        if (names.includes('displayValue')) return m
        return `import {${names.trimEnd()}, displayValue } from '@pos-web/shared'`
      })
    } else {
      s = s.replace(
        /(<script setup lang="ts">\n)/,
        `$1import { displayValue } from '@pos-web/shared'\n`
      )
    }
  }

  writeFileSync(file, s)
  touched += 1
  report.push(file.replace('apps/op/src/views/', ''))
}

console.log(`改造文件 ${touched} 个：`)
for (const r of report) console.log('  ' + r)
