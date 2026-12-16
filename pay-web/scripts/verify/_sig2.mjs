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
  for (const path of ['/admin/channel/allocation', '/admin/finance/settlements', '/admin/risk/rules', '/admin/govern/logs']) {
    await cdp.goto('about:blank', 120)
    await cdp.goto('http://127.0.0.1:5299' + path, 2200)
    await new Promise((r) => setTimeout(r, 2600))
    const sig = await cdp.eval(`(() => {
      const h1 = [...document.querySelectorAll('h1')].map(e => e.innerText.trim());
      const ths = [...document.querySelectorAll('table thead th')].map(e => e.innerText.trim());
      return JSON.stringify({ h1, ths: ths.slice(0, 5), url: location.pathname });
    })()`)
    console.log(path, '→', sig)
  }
} finally { cdp.close() }
