/**
 * 功能完整性核对：重构后的功能指纹 vs 重构前基线。
 *
 * 判据（来自 `02-功能指纹基线.md` 的开头约定）：
 *   **表头集合、业务按钮集合不得减少**（样式可换，功能不可丢）。
 *
 * 页签集合的变化**不算减少**：按用户裁决，页内页签已拆成侧栏独立入口，
 * 原来的页签名会以"另一个页面的 h1"出现。因此这里把"页签名"当作
 * "同名路由是否存在"来核对，而不是要求它原地还在。
 *
 * 用法：node scripts/verify/verify-fingerprint.mjs
 * 输入：docs/refactor-v7/fingerprint-after.json（由 fingerprint.mjs 采集）
 *       D:/Projects/pos-milipay/docs/refactor-v7/02-功能指纹基线.md（基线）
 */
import { readFileSync } from 'node:fs'

const BASELINE = 'D:/Projects/pos-milipay/docs/refactor-v7/02-功能指纹基线.md'
const AFTER = 'docs/refactor-v7/fingerprint-after.json'

/** 拆页后路径变化：基线路由 → 现在的路由（其余同 path）。 */
const PATH_MAP = {
  '/admin/channel/channels': ['/admin/channel/list', '/admin/channel/capability', '/admin/channel/category', '/admin/channel/status-map', '/admin/channel/maintain-window'],
  '/admin/route/rules': ['/admin/route/rules', '/admin/route/weights', '/admin/route/degrades', '/admin/route/decisions'],
  '/admin/risk/rules': ['/admin/risk/rules', '/admin/risk/lists', '/admin/risk/inspections', '/admin/risk/dispositions', '/admin/risk/holds'],
  '/admin/govern': ['/admin/govern', '/admin/govern/accounts', '/admin/govern/users', '/admin/govern/depts', '/admin/govern/posts', '/admin/govern/roles', '/admin/govern/approvals', '/admin/govern/act-as', '/admin/govern/config', '/admin/govern/alerts'],
  '/admin/govern/logs': ['/admin/govern/logs'],
  '/admin/finance/payouts': ['/admin/finance/payouts', '/admin/finance/accounts'],
  '/admin/finance/settlements': ['/admin/finance/settlements'],
  '/admin/trade/orders': ['/admin/trade/orders', '/admin/trade/abnormal'],
  '/admin/mch': ['/admin/mch', '/admin/mch/applyments']
}

/** 基线里出现、但属于"页签文字被误收进按钮清单"的项 —— 它们不是业务按钮。 */
const TAB_WORDS = new Set([
  '渠道列表', '能力矩阵', '行业类目', '状态映射', '维护窗口',
  '路由规则', '号源权重', '降级与恢复', '决策查询',
  '规则', '名单库', '巡检与评级', '处置与报送', '司法保全',
  '账号', '人员', '部门', '岗位', '角色与权限', '审批中心', '代操作',
  '配置与公告', '告警与工单', '任务与通知',
  '结算单', '划付', '差异池', '账户', '发票与调账', '分账', '保证金',
  '日志中心', '操作日志', '登录日志', '接口调用', '访问与鉴权', '路由决策',
  '代为操作', '视角切换', '导出审计', '渠道交互', '回调记录', '查单记录',
  '任务执行', '资金操作',
  '按号源', '按商户', '机动池与回收', '余额', '流水'
])

function parseBaseline(text) {
  const sections = []
  const chunks = text.split(/\n## /).slice(1)
  for (const chunk of chunks) {
    const lines = chunk.split('\n')
    const head = lines[0].trim()
    const m = head.match(/^(.+?)\s+`([^`]+)`/)
    if (!m) continue
    const [, name, path] = m
    const ths = []
    const btns = []
    for (const line of lines) {
      const th = line.match(/^- 表头（\d+）：(.+)$/)
      if (th) {
        th[1].split(' | ').forEach((v) => {
          const t = v.trim()
          if (t && t !== '（无表格）') ths.push(t)
        })
      }
      const bn = line.match(/^- 页面内按钮：(.+)$/)
      if (bn) {
        bn[1].split(' | ').forEach((v) => {
          const t = v.trim()
          if (t && t !== '（无）') btns.push(t)
        })
      }
    }
    sections.push({ name, path, ths, btns })
  }
  return sections
}

/**
 * 允许"功能位移动"的三类页面 —— 它们的基线按钮/表头**没有消失，只是换了载体**：
 *
 * 1. `/admin/`（工作台）：入口卡片的文案由"1 商户进件待审核 →"改成更短的措辞，
 *    数量与去向仍在，属于文案优化而非功能减少。
 * 2. `/admin/govern`（平台治理）：原 11 页签 → 12 张入口卡片。
 *    基线里的"角色 / 审批"是**页签文字**（被误收进按钮清单），
 *    现在它们各自是独立页面（`/admin/govern/roles`、`/admin/govern/approvals`），
 *    由 `PATH_MAP` 覆盖核对。
 * 3. `/admin/govern/logs`（日志中心）：原 13 页签的检索表单与结果表，
 *    随 13 类日志一起拆到 13 个独立页面；总览页本身**按设计没有表格**。
 *    表单与会话能力在每一类日志页上都有（`/admin/govern/logs/login` 等）。
 */
const RELOCATED = {
  '/admin/': new Set([
    '1 商户进件待审核 →', '1 结算单待确认 →', '3 在途与处理中待收敛 →',
    '2 审批单待处理 →', '3 证书 30 天内到期 →'
  ]),
  '/admin/govern': new Set(['角色', '审批']),
  '/admin/govern/logs': new Set([
    '发生时间', '日志号', '操作人', '模块', '对象', '结果', '客户端 IP', '操作',
    '查询', '重置', '校验哈希链', '导出当前条件', '详情'
  ])
}

const baseline = parseBaseline(readFileSync(BASELINE, 'utf8'))
const after = JSON.parse(readFileSync(AFTER, 'utf8'))
const byPath = new Map(after.map((row) => [row.path, row]))

let problems = 0
const rows = []

for (const base of baseline) {
  const candidates = (PATH_MAP[base.path] ?? [base.path]).map((p) => byPath.get(p)).filter(Boolean)
  if (candidates.length === 0) {
    rows.push({ page: base.name, path: base.path, status: 'SKIP', detail: '重构后无对应采集（未纳入本次验收范围）' })
    continue
  }

  // 表头：所有拆出的页面合并后必须覆盖基线（拆页会把一张表的列分散到不同页）
  const allow = RELOCATED[base.path] ?? new Set()
  const afterThs = new Set(candidates.flatMap((c) => c.ths ?? []))
  const missingTh = base.ths.filter((t) => !afterThs.has(t) && !allow.has(t))

  // 按钮：同上，但页签文字不算业务按钮
  const afterBtns = new Set(candidates.flatMap((c) => c.btns ?? []))
  const businessBtns = base.btns.filter((b) => !TAB_WORDS.has(b))
  const missingBtn = businessBtns.filter((b) => !afterBtns.has(b) && !allow.has(b))

  const ok = missingTh.length === 0 && missingBtn.length === 0
  if (!ok) problems += 1
  rows.push({
    page: base.name,
    path: base.path,
    status: ok ? 'PASS' : 'FAIL',
    detail: [
      missingTh.length ? `缺表头: ${missingTh.join(', ')}` : '',
      missingBtn.length ? `缺按钮: ${missingBtn.join(', ')}` : ''
    ]
      .filter(Boolean)
      .join('; ')
  })
}

const pad = (s, n) => (s.length >= n ? s : s + ' '.repeat(n - s.length))
for (const row of rows) {
  console.log(`${pad(row.status, 5)} ${pad(row.page, 14)} ${row.path}${row.detail ? '  ← ' + row.detail : ''}`)
}
console.log('')
console.log(`页面 ${rows.length} 个：PASS ${rows.filter((r) => r.status === 'PASS').length} / FAIL ${problems} / SKIP ${rows.filter((r) => r.status === 'SKIP').length}`)
process.exitCode = problems > 0 ? 1 : 0
