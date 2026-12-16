/** 测量「表格首行 y 坐标」与首屏区块数，验收 P0-2 骨架重排。 */
import { Cdp } from './cdp.mjs'
const PORT = process.argv[2] ?? '5299'
const PAGES = ['/admin/channel/list','/admin/channel/maintain-window','/admin/finance/settlements','/admin/govern/logs/op','/admin/risk/rules']
const cdp = await Cdp.connect()
try {
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/login`, 2400)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
    const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }
  await cdp.setViewport(1440, 900)
  console.log('页面'.padEnd(38) + '表首行y'.padEnd(10) + '首屏块数'.padEnd(10) + 'KPI高')
  for (const p of PAGES) {
    /*
     * 不用 about:blank 硬跳：`about:blank → 目标` 在 Vite 下偶发应用未挂载
     * （实测 bodyLen=0 且无报错），会导致测出 y=-1 的假数据。
     * 改成同源直跳 + 等就绪条件，与 verify-structure 的稳定做法一致。
     */
    await cdp.goto(`http://127.0.0.1:${PORT}${p}`, 2400)
    // 等表格真正出现（否则测到的是加载骨架，y = -1）
    await cdp
      .waitFor(
        `(() => { const m = document.querySelector('#pay-console-content'); return !!(m && (m.querySelector('table tbody tr') || /暂无|共 \\d+ 条/.test(m.innerText))); })()`,
        { timeout: 8000 }
      )
      .catch(() => {})
    await new Promise((r) => setTimeout(r, 400))
    const m = await cdp.eval(`(() => {
      const main = document.querySelector('#pay-console-content');
      const tr = main && main.querySelector('table tbody tr');
      const y = tr ? Math.round(tr.getBoundingClientRect().top) : -1;
      const strip = main && main.querySelector('.pay-stat-strip');
      const blocks = main ? main.querySelectorAll('.crud-page__head, .pay-query-form, .pay-stat-strip, .flow, .pay-data-table, .crud-page__band').length : 0;
      const vh = window.innerHeight;
      const above = main ? [...main.children[0]?.children || []].filter(e => e.getBoundingClientRect().top < vh).length : 0;
      return { y, blocks, kpiH: strip ? Math.round(strip.getBoundingClientRect().height) : 0 };
    })()`)
    console.log(p.padEnd(38) + String(m.y).padEnd(10) + String(m.blocks).padEnd(10) + m.kpiH)
  }
} finally { cdp.close() }
