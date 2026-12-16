import { Cdp } from './cdp.mjs'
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
  // 反复在两页之间切，记录失败率与错误
  let fail = 0
  for (let i = 0; i < 8; i++) {
    const target = i % 2 === 0 ? '/admin/channel/status-map' : '/admin/channel/allocation'
    await cdp.goto('about:blank', 100)
    await cdp.goto('http://127.0.0.1:5299' + target, 1800)
    const path = await cdp.eval('location.pathname')
    const ok = path === target
    if (!ok) fail++
    console.log((ok ? 'OK   ' : 'FAIL ') + target + ' → ' + path + ' | errs=' + JSON.stringify(cdp.pageErrors.slice(-1)).slice(0, 150))
  }
  console.log('fail rate:', fail, '/ 8')
} finally { cdp.close() }
