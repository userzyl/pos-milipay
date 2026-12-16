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
  const btn = await cdp.eval('(()=>{const t=[...document.querySelectorAll("button")].find(x=>x.innerText.trim()==="新建渠道");const r=t.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  await cdp.clickAt(btn.x, btn.y)
  await cdp.waitFor('!!document.querySelector(".pay-modal__panel")',{timeout:6000})
  await new Promise(r=>setTimeout(r,600))
  const states = ['standard','wide','full']
  for (const s of states) {
    if (s !== 'standard') {
      await cdp.eval(`document.querySelector('.pay-modal__size')?.click()`)
      await new Promise(r=>setTimeout(r,650))
    }
    const m = await cdp.eval('(() => { const p=document.querySelector(".pay-modal__panel"); const r=p.getBoundingClientRect(); return { w:Math.round(r.width), h:Math.round(r.height), vw:innerWidth, vh:innerHeight, radius:getComputedStyle(p).borderRadius, pressed:document.querySelector(".pay-modal__panel")?.getAttribute("data-dialog-size"), label:document.querySelector(".pay-modal__size")?.getAttribute("aria-label") } })()')
    console.log(s, JSON.stringify(m))
    await cdp.screenshot(`docs/refactor-v7/shots/ui-dialog-${s}.png`)
  }
} finally { cdp.close() }
