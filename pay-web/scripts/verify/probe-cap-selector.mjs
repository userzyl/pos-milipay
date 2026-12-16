import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('about:blank',100)
  await cdp.goto('http://127.0.0.1:5299/admin/channel/capability', 3200)
  const r = await cdp.eval('({ h1: [...document.querySelectorAll("h1")].map(e=>e.innerText.trim()), selectCount: document.querySelectorAll("select").length, rows: document.querySelectorAll("table tbody tr").length, kpi: [...document.querySelectorAll(".pay-stat-strip__number")].map(e=>e.innerText.trim()), bodyHead: document.body.innerText.slice(0,300).replace(/\\n/g," | ") })')
  console.log(JSON.stringify(r,null,1))
  await cdp.screenshot('docs/refactor-v7/shots/verify-cap.png')
} finally { cdp.close() }
