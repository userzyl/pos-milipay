import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.send('Network.enable'); await cdp.send('Network.clearBrowserCache')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/risk/rules','/admin/channel/sources','/admin/channel/integration']) {
    await cdp.goto('about:blank',150)
    await cdp.goto('http://127.0.0.1:5299'+p, 3000)
    await new Promise(r=>setTimeout(r,700))
    const r = await cdp.eval('({ landed: location.pathname+location.search, h1:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()), crumb:[...document.querySelectorAll(".pay-console__crumbs > *")].filter(e=>!String(e.className).includes("sep")).map(e=>e.innerText.trim()) })')
    console.log(p, '->', JSON.stringify(r))
  }
} finally { cdp.close() }
