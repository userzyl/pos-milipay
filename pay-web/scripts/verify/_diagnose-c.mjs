/** 复现门禁的循环，打印每步的 pathname / h1，看是否"错位一页"。 */
import { Cdp } from './cdp.mjs'
import { readFileSync } from 'node:fs'
const T = JSON.parse(readFileSync('D:/Projects/pos-milipay/docs/refactor-v7/04-目标路由清单.json', 'utf8'))
const leaves = T.ends.op.leaves.slice(0, 12)
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
    const b = await cdp.eval(`(() => { const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录')); if(!x) return null; const r=x.getBoundingClientRect(); return {x:r.x+r.width/2,y:r.y+r.height/2} })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }
  for (const leaf of leaves) {
    await cdp.goto('about:blank', 100)
    await cdp.goto(`http://127.0.0.1:5299${leaf.path}`, 1800)
    await cdp.waitFor(
      `location.pathname === ${JSON.stringify(leaf.path)} &&
       (() => { const h = document.querySelectorAll('h1').length; if (!h) return false;
         const t = document.querySelectorAll('table').length; if (!t) return true;
         return document.querySelectorAll('table thead th').length > 0 })()`,
      { timeout: 9000 }
    ).catch(() => {})
    await new Promise((r) => setTimeout(r, 300))
    const r = await cdp.eval(`JSON.stringify({
      path: location.pathname,
      h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()),
      ths: [...document.querySelectorAll('table thead th')].map(e=>e.innerText.trim()).slice(0,3)
    })`)
    console.log(leaf.path, '→', r.slice(0, 200))
  }
} finally { cdp.close() }
