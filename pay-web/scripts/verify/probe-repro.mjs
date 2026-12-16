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
  const seq = ['/admin/channel/channels','/admin/channel/capability','/admin/channel/category']
  for (const p of seq) {
    await cdp.goto('about:blank',100)
    await cdp.goto('http://127.0.0.1:5299'+p, 1800)
    const s = []
    for (let i=0;i<6;i++){ await new Promise(r=>setTimeout(r,250)); s.push(await cdp.eval('location.pathname+" :: "+(document.querySelectorAll("h1")[0]?.innerText||"?").trim()')) }
    console.log(p); s.forEach((x,i)=>console.log('  ',i,x))
  }
} finally { cdp.close() }
