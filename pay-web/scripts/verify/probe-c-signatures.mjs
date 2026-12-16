import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3200)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/mch/qualifications','/admin/finance/settlements','/admin/saas/tenants']) {
    await cdp.goto('about:blank',120)
    await cdp.goto('http://127.0.0.1:5299'+p, 2500)
    await cdp.waitFor('document.querySelectorAll("h1").length>0 && document.querySelectorAll("table thead th").length>0', { timeout: 8000 }).catch(()=>{})
    await new Promise(r=>setTimeout(r,500))
    const r = await cdp.eval('({ url:location.pathname, h1:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()), ths:[...document.querySelectorAll("table thead th")].map(e=>e.innerText.trim()).slice(0,6) })')
    console.log(JSON.stringify(r))
  }
} finally { cdp.close() }
