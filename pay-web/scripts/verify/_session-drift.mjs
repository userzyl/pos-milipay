import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const PATHS = ['/admin/channel/allocation','/admin/finance/settlements','/admin/risk/rules','/admin/govern/logs','/admin/channel/credentials','/admin/dm','/admin/channel/channels','/admin/mch','/admin/saas/plans','/admin/open/apps']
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
  for (const path of PATHS) {
    await cdp.goto('about:blank', 120)
    await cdp.goto('http://127.0.0.1:5299' + path, 1800)
    await new Promise((r) => setTimeout(r, 1400))
    const url = await cdp.eval('location.pathname')
    console.log((url === path ? 'OK  ' : 'BOUNCED ') + path + ' → ' + url)
  }
} finally { cdp.close() }
