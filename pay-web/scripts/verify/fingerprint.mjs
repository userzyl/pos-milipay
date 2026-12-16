/**
 * 逐页采集功能指纹（表头 / 按钮 / 页内页签），与重构前基线对比。
 * 用法：node scripts/verify/fingerprint.mjs 5299
 */
import { Cdp } from './cdp.mjs'

const port = process.argv[2] ?? '5299'
const PAGES = [
  ['工作台', '/admin/'],
  ['渠道列表', '/admin/channel/list'],
  ['能力矩阵', '/admin/channel/capability'],
  ['行业类目', '/admin/channel/category'],
  ['状态映射', '/admin/channel/status-map'],
  ['维护窗口', '/admin/channel/maintain-window'],
  ['号源列表', '/admin/channel/sources'],
  ['服务商管理', '/admin/sp'],
  ['商户管理', '/admin/mch'],
  ['进件审核', '/admin/mch/applyments'],
  ['直连商户', '/admin/dm'],
  ['交易流水', '/admin/trade/orders'],
  ['异常池', '/admin/trade/abnormal'],
  ['结算单', '/admin/finance/settlements'],
  ['对账与差异', '/admin/finance/recon'],
  ['路由规则', '/admin/route/rules'],
  ['号源权重', '/admin/route/weights'],
  ['风控规则', '/admin/risk/rules'],
  ['名单库', '/admin/risk/lists'],
  ['司法保全', '/admin/risk/holds'],
  ['开放应用', '/admin/open/apps'],
  ['套餐档位', '/admin/saas/plans'],
  ['租户生命周期', '/admin/saas/tenants'],
  ['平台治理', '/admin/govern'],
  ['账号', '/admin/govern/accounts'],
  ['角色与权限', '/admin/govern/roles'],
  ['审批中心', '/admin/govern/approvals'],
  ['日志中心', '/admin/govern/logs'],
  ['登录日志', '/admin/govern/logs/login'],
  ['回调记录', '/admin/govern/logs/callback'],
  ['资金操作', '/admin/govern/logs/fund'],
]

const cdp = await Cdp.connect()
const report = []
try {
  await cdp.goto(`http://127.0.0.1:${port}/admin/login`, 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => {
      const btns=[...document.querySelectorAll('button')];
      const i=btns.findIndex(x=>x.innerText.includes('登录'));
      if(i<0) return null;
      const r=btns[i].getBoundingClientRect();
      return {x:r.x+r.width/2,y:r.y+r.height/2};
    })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }

  for (const [name, path] of PAGES) {
    /*
     * 先落到 about:blank 再 goto，强制一次真正的整页导航。
     *
     * 为什么必须这样：同 origin 下连续 `Page.navigate` 到不同 path 时，
     * 浏览器可能把它当作 SPA 内部的 pushState 处理，上一次的 DOM 还在，
     * 采集到的是**上一个页面**的内容 —— 这会让"功能完整性核对"完全没有意义
     * （实测：访问 /admin/channel/list 采到的是开放应用页的 8 个表头）。
     */
    await cdp.goto('about:blank', 120)
    await cdp.goto(`http://127.0.0.1:${port}${path}`, 900)
    /*
     * 等表格"真的出现"再采集，而不是固定睡一会儿。
     * 固定睡眠在快机器上会采到加载骨架（0 表头），在慢机器上又不稳定——
     * 这正是上一轮 10 个页面被误判成"功能丢失"的原因。
     * 判定：内容区出现 table 或出现明确的状态文案（空态/无权限/错误）。
     */
    await cdp
      .waitFor(
        `(() => {
          const m = document.querySelector('#pay-console-content');
          if (!m) return false;
          if (m.querySelector('table thead th')) return true;
          const t = m.innerText;
          return /暂无|没有|无访问权限|加载失败|待处理|暂无数据/.test(t) && t.length > 40;
        })()`,
        { timeout: 3500, label: path }
      )
      .catch(() => {})
    await new Promise((r) => setTimeout(r, 400))
    const data = await cdp.eval(`(() => {
      const MAIN = document.querySelector('#pay-console-content');
      if (!MAIN) return { error: 'no main' };
      const ths = [...MAIN.querySelectorAll('table thead th')].map((t) => t.innerText.trim()).filter(Boolean);
      const btns = [...MAIN.querySelectorAll('button, a.link-button, a.button')]
        .map((b) => (b.innerText || '').trim())
        .filter((t) => t && t.length <= 24);
      const innerTabs = MAIN.querySelectorAll('[role="tablist"] [role="tab"]').length;
      return {
        h1: (MAIN.querySelector('h1')?.innerText || '').trim(),
        ths,
        btns: [...new Set(btns)],
        innerTabs,
        bodyLen: MAIN.innerText.length
      };
    })()`)
    report.push({ name, path, ...data })
    if (data.ths === undefined) {
      console.log(`${name.padEnd(12)} ⚠采集失败 ${path}`)
      continue
    }
    const tabFlag = data.innerTabs > 0 ? ` ⚠页内页签${data.innerTabs}` : ''
    console.log(`${name.padEnd(12)} 表头${String(data.ths.length).padStart(2)} 按钮${String(data.btns.length).padStart(2)}${tabFlag}  ${path}`)
  }
} finally {
  cdp.close()
}

const withTabs = report.filter((r) => r.innerTabs > 0)
console.log('')
console.log('页内页签残留页数：', withTabs.length, withTabs.map((r) => r.name).join('、') || '（无）')
const fs = await import('node:fs')
fs.writeFileSync('docs/refactor-v7/fingerprint-after.json', JSON.stringify(report, null, 2))
console.log('已写出 docs/refactor-v7/fingerprint-after.json')
