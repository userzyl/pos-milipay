import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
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
  for (const [p,n] of [['/admin/qrcode','v12-qrcode'],['/admin/open/whitelabel','v12-whitelabel'],['/admin/govern/regions','v12-regions']]) {
    await cdp.goto('about:blank', 120)
    await cdp.goto('http://127.0.0.1:5299'+p, 2200)
    await cdp.screenshot('docs/refactor-v7/shots/'+n+'.png')
    console.log('OK', p)
  }
} finally { cdp.close() }
