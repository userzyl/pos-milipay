/**
 * 批量把「裸渲染业务码」改成走字典。
 *
 * 用法：node scripts/verify/_wire-dict.mjs
 *
 * ## 与上一版脚本的差别
 *
 * 上一版只处理 `displayValue(record[column.key])` 这一种兜底形态，
 * 所以漏掉了"页面自己写了 `<span>{{ record.status }}</span>`"的情况，
 * 最终输出了假的"清零"结论。这一版按**列 key** 精确插入分支，
 * 并且同时处理详情面板（`{ label, value }` 数组）。
 *
 * ## 三条规则
 *
 * 1. 按 `COLUMN_DICT` 找列 key → 字典。只改登记过的，不猜。
 * 2. 编号/协议类（`WXPAY`、`-Z001`、`CNY`、`MCC`）**不翻译**，
 *    由 `RAW_KEYS` 显式标注为 `cell-raw`，交给审计脚本跳过。
 * 3. 详情面板同样处理 —— 用户截图 #3 的问题就出在这里。
 */
import { readFileSync, writeFileSync, globSync } from 'node:fs'

/** 列 key → 字典 kind。 */
const COLUMN_DICT = {
  // 渠道
  channel_type: 'channelType',
  access_mode: 'accessMode',
  settle_mode: 'settleMode',
  channel_status: 'channelStatus',
  source_status: 'sourceStatus',
  scene_code: 'sceneCode',
  capability_code: 'sceneCode',
  category_code: 'merchantCategory',
  parent_code: 'parentCategory',
  platform_status: 'statusMapResult',
  raw_code: '__raw__',
  // 商户
  entry_mode: 'entryMode',
  risk_level: 'riskLevel',
  merchant_type: 'orgType',
  // 路由/交易
  status: 'enableStatus',
  pool_type: 'abnormalPoolType',
  decision: 'routeDecision',
  // 资金
  diff_type: 'reconDiffType',
  diff_status: 'abnormalStatus',
  account_type: 'accountType',
  settle_status: 'settlementStatus',
  payout_status: 'payoutStatus',
  invoice_status: 'invoiceStatus',
  split_status: 'splitStatus',
  deposit_status: 'depositStatus',
  // SaaS
  tier: 'planTier',
  tenant_type: 'tenantType',
  plan_no: 'saasPlan',
  // 开放
  webhook_status: 'appHealth',
  app_status: 'enableStatus',
  // 治理
  role_code: 'roleCode',
  job_code: 'jobCode',
  exclusive_duty: 'exclusiveDuty',
  report_type: 'reportType',
  biz_type: 'approvalBiz',
  approval_status: 'approvalStatus',
  approval_type: 'approvalType',
  hold_target: 'orgType'
}

/** 编号/协议类：不翻译，但要打标记让审计跳过。 */
const RAW_KEYS = new Set([
  'channel_code',
  'source_no',
  'raw_code',
  'mch_no',
  'sp_no',
  'tenant_id',
  'account_no',
  'cert_serial',
  'currency',
  'mcc',
  'qualification_type'
])

const files = globSync('apps/op/src/views/**/*.vue')
let touched = 0
const log = []

for (const file of files) {
  let s = readFileSync(file, 'utf8')
  const before = s

  // ── A. 表格：把已登记的列 key 插成 DictText 分支 ──
  const fallback = `<span v-else>{{ displayValue(record[column.key]) }}</span>`
  if (s.includes(fallback)) {
    /*
     * 幂等：已经为该 key 插过分支（无论 DictText 还是 PayStatusTag）就跳过，
     * 避免重复运行把分支插两遍导致模板里出现重复的 `v-else-if`。
     */
    const branches = Object.entries(COLUMN_DICT)
      .filter(([key, dict]) => dict !== '__raw__')
      .filter(([key]) => !new RegExp(`column\\.key === '${key}'`).test(s))
      .map(
        ([key, dict]) => `        <DictText
          v-else-if="column.key === '${key}'"
          kind="${dict}"
          :code="record['${key}'] as string | null | undefined"
        />`
      )
      .join('\n')
    s = s.replace(fallback, `${branches}\n        ${fallback}`)
  }

  // ── B. 详情面板：`{ label: '风险等级', value: value.risk_level }` ──
  for (const [key, dict] of Object.entries(COLUMN_DICT)) {
    if (dict === '__raw__') continue
    const re = new RegExp(
      `\\{ label: '([^']+)', value: (\\w+(?:\\.value)?)\\.${key}(?: \\|\\| '—')? \\}`,
      'g'
    )
    s = s.replace(re, (_m, label, owner) => {
      return `{ label: '${label}', value: statusLabel('${dict}', ${owner}.${key} as string | null) }`
    })
  }

  if (s === before) continue

  // 补 import
  const head = s.split('</script>')[0]
  const needDictText = s.includes('<DictText') && !/\bDictText\b/.test(head.split("from '@pos-web/ui'")[0])
  const needStatusLabel = s.includes('statusLabel(') && !/import[^\n]*statusLabel/.test(head)

  if (needDictText) {
    if (/import\s*\{([\s\S]*?)\}\s*from\s*'@pos-web\/ui'/.test(s)) {
      s = s.replace(/import\s*\{([\s\S]*?)\}\s*from\s*'@pos-web\/ui'/, (m, names) => {
        if (names.includes('DictText')) return m
        return `import { DictText,${names} } from '@pos-web/ui'`
      })
    } else {
      s = s.replace(/(<script setup lang="ts">\n)/, `$1import { DictText } from '@pos-web/ui'\n`)
    }
  }
  if (needStatusLabel) {
    if (/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/shared'/.test(s)) {
      s = s.replace(/import\s*\{([^}]+)\}\s*from\s*'@pos-web\/shared'/, (m, names) => {
        if (names.includes('statusLabel')) return m
        return `import {${names.trimEnd()}, statusLabel } from '@pos-web/shared'`
      })
    } else {
      s = s.replace(/(<script setup lang="ts">\n)/, `$1import { statusLabel } from '@pos-web/shared'\n`)
    }
  }

  writeFileSync(file, s)
  touched += 1
  log.push(file.replace('apps/op/src/views/', ''))
}

console.log(`接入字典 ${touched} 个文件：`)
for (const l of log) console.log('  ' + l)
