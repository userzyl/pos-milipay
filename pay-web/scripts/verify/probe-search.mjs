/** 扫所有列表页：有没有搜索框。用于"列表缺少搜索框"这件事的验收。 */
import { Cdp } from './cdp.mjs'
import { readFileSync } from 'node:fs'
const T = JSON.parse(readFileSync('D:/Projects/pos-milipay/docs/refactor-v7/04-目标路由清单.json', 'utf8'))
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2400)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
    const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }
  const missing = []
  for (const leaf of T.ends.op.leaves) {
    await cdp.goto(`http://127.0.0.1:5299${leaf.path}`, 1800)
    await new Promise((r) => setTimeout(r, 700))
    const m = await cdp.eval(`(() => {
      const main = document.querySelector('#pay-console-content');
      if (!main) return null;
      const hasTable = !!main.querySelector('table');
      if (!hasTable) return null;
      return {
        inputs: main.querySelectorAll('input[type=search], input:not([type])').length,
        selects: main.querySelectorAll('select').length,
        rows: main.querySelectorAll('table tbody tr').length
      };
    })()`)
    if (m && m.rows > 0 && m.inputs === 0) missing.push(`${leaf.path}  ${leaf.label}  rows=${m.rows}`)
  }
  console.log(`有表格但无搜索框的页面: ${missing.length}`)
  for (const x of missing) console.log('  ' + x)
} finally { cdp.close() }
