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
  for (const p of ['/admin/channel/channels','/admin/sp']) {
    await cdp.goto('about:blank',120)
    await cdp.goto('http://127.0.0.1:5299'+p, 2500)
    // 连续采样 12 次，看稳定性
    const samples = []
    for (let i=0;i<8;i++){ await new Promise(r=>setTimeout(r,400))
      const s = await cdp.eval('JSON.stringify({p:location.pathname, h:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()).join("|"), tq:document.querySelectorAll("table thead th").length, r:document.querySelectorAll("table tbody tr").length})')
      samples.push(s)
    }
    console.log(p, '样本:'); samples.forEach((s,i)=>console.log('  ',i,s))
  }
} finally { cdp.close() }
