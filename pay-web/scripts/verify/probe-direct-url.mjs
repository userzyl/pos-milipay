import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.send('Network.setCacheDisabled', { cacheDisabled: true })
  await cdp.send('Network.clearBrowserCache')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3200)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2600)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  // 整页直连（强制 reload）
  await cdp.goto('about:blank',150)
  await cdp.goto('http://127.0.0.1:5299/admin/govern/dicts', 3500)
  await new Promise(r=>setTimeout(r,1200))
  const r = await cdp.eval('({ url: location.pathname, h1:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()), head:(document.querySelector("#pay-console-content")?.innerText||"").slice(0,150).replace(/\\n/g," | ") })')
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
