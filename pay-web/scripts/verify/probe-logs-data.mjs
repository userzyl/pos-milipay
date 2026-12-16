import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/govern/logs/login','/admin/govern/logs/api','/admin/govern/logs/op']) {
    await cdp.goto('about:blank',100)
    await cdp.goto('http://127.0.0.1:5299'+p, 3000)
    await new Promise(r=>setTimeout(r,600))
    const r = await cdp.eval('({ h1:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()), rows: document.querySelectorAll("table tbody tr").length, hasTable: !!document.querySelector("table"), empty: (document.querySelector(".pay-page-state")?.innerText||"").slice(0,80), bodyLen: document.body.innerText.length })')
    console.log(p, '->', JSON.stringify(r))
  }
} finally { cdp.close() }
