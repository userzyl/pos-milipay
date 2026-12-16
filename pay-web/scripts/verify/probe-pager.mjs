import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/govern/logs/op','/admin/trade/orders','/admin/govern/exports','/admin/risk/rules']) {
    await cdp.goto('about:blank',120); await cdp.goto('http://127.0.0.1:5299'+p, 2800)
    const r = await cdp.eval('({ path:location.pathname, rows: document.querySelectorAll("#pay-console-content table tbody tr").length, pager: !!document.querySelector("#pay-console-content .pay-table-pager"), inputs: document.querySelectorAll("#pay-console-content input").length, selects: document.querySelectorAll("#pay-console-content select").length })')
    console.log(JSON.stringify(r))
  }
} finally { cdp.close() }
