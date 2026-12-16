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
  await cdp.goto('http://127.0.0.1:5299/admin/channel/channels', 3000)
  const btns = await cdp.eval('[...document.querySelectorAll("button")].map((b,i)=>({i, t:b.innerText.trim().slice(0,20), disabled:b.disabled, cls:b.className.slice(0,40)})).filter(x=>x.t)')
  console.log('按钮清单:', JSON.stringify(btns, null, 1).slice(0, 1800))
} finally { cdp.close() }
