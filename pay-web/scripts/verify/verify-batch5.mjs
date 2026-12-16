import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const R = {}
try {
  await cdp.goto('about:blank', 200)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3000)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('about:blank', 150)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})

  // A. 8 页搜索
  R.search = {}
  for (const p of ['/admin/channel/capability','/admin/channel/status-map','/admin/channel/maintain-window','/admin/channel/allocation','/admin/channel/credentials','/admin/channel/integration','/admin/route/weights','/admin/govern/approvals']) {
    await cdp.goto('about:blank', 120)
    await cdp.goto('http://127.0.0.1:5299'+p, 1600)
    await cdp.waitFor('document.body.innerText.length > 300', { timeout: 6000 }).catch(()=>{})
    R.search[p] = await cdp.eval('({ inputs: document.querySelectorAll("#pay-console-content input").length, selects: document.querySelectorAll("#pay-console-content select").length })')
  }
  // B/C/D/E 新页面
  for (const [k,p] of [['qrcode','/admin/qrcode'],['whitelabel','/admin/open/whitelabel'],['regions','/admin/govern/regions']]) {
    await cdp.goto('about:blank', 120)
    await cdp.goto('http://127.0.0.1:5299'+p, 1800)
    await cdp.waitFor('document.body.innerText.length > 200', { timeout: 6000 }).catch(()=>{})
    R[k] = await cdp.eval('({ h1:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()), rows: document.querySelectorAll("#pay-console-content table tbody tr").length, inputs: document.querySelectorAll("#pay-console-content input").length, btns:[...new Set([...document.querySelectorAll("#pay-console-content button")].map(b=>b.innerText.trim()).filter(t=>t&&t.length<12))].slice(0,8) })')
  }
  // E. 导航红点角标
  await cdp.goto('about:blank', 120)
  await cdp.goto('http://127.0.0.1:5299/admin/', 2200)
  R.badge = await cdp.eval('({ badgeEls: document.querySelectorAll(".pay-console__badge, [class*=badge]").length, badgeTexts: [...document.querySelectorAll(".pay-console__badge, [class*=badge]")].map(e=>e.innerText.trim()).filter(Boolean).slice(0,8) })')
  console.log(JSON.stringify(R, null, 1))
} finally { cdp.close() }
