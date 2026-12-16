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
  await cdp.goto('about:blank',150); await cdp.goto('http://127.0.0.1:5299/admin/risk/rules', 3000)
  const info = await cdp.eval(`(() => {
    const btns = [...document.querySelectorAll('#pay-console-content button')].map(b=>({t:b.innerText.trim(), cls:b.className.slice(0,30)}));
    const detailBtn = btns.find(b=>b.t==='详情');
    return { rows: document.querySelectorAll('#pay-console-content table tbody tr').length, btns: btns.map(b=>b.t).slice(0,14), detailBtn };
  })()`)
  console.log('表格/按钮:', JSON.stringify(info, null, 1))
  const det = await cdp.eval('(()=>{const b=[...document.querySelectorAll("#pay-console-content button")].find(x=>x.innerText.trim()==="详情");if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if (det) {
    await cdp.clickAt(det.x, det.y)
    await new Promise(r=>setTimeout(r,1500))
    const r = await cdp.eval('({ modal: !!document.querySelector(".pay-modal__panel"), anyDialog: !!document.querySelector("[role=dialog]"), txt: (document.querySelector(".pay-modal__panel")?.innerText||"").slice(0,300).replace(/\\n/g," | ") })')
    console.log('点击后:', JSON.stringify(r, null, 1))
  }
} finally { cdp.close() }
