import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const R = {}
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3200)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})

  // 1. 风控规则详情弹窗
  await cdp.goto('about:blank',150); await cdp.goto('http://127.0.0.1:5299/admin/risk/rules', 2800)
  const det = await cdp.eval('(()=>{const b=[...document.querySelectorAll("button")].find(x=>x.innerText.trim()==="详情");if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(det){ await cdp.clickAt(det.x,det.y); await new Promise(r=>setTimeout(r,1300))
    R.riskDetail = await cdp.eval('({ isModal: !!document.querySelector(".pay-modal__panel"), text: (document.querySelector(".pay-modal__panel")?.innerText||"").slice(0,500).replace(/\\n/g," | "), hasUndefined: /undefined/.test(document.querySelector(".pay-modal__panel")?.innerText||"") })') }

  // 2. 直连商户渠道配置
  await cdp.goto('about:blank',150); await cdp.goto('http://127.0.0.1:5299/admin/dm', 2800)
  R.dm = await cdp.eval('({ hasChannelConfig: /渠道配置|渠道参数/.test(document.querySelector("#pay-console-content")?.innerText||""), btns: [...new Set([...document.querySelectorAll("#pay-console-content button")].map(b=>b.innerText.trim()).filter(t=>t&&t.length<14))].slice(0,14) })')
  // 点渠道配置
  const cc = await cdp.eval('(()=>{const b=[...document.querySelectorAll("button")].find(x=>/渠道配置/.test(x.innerText));if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(cc){ await cdp.clickAt(cc.x,cc.y); await new Promise(r=>setTimeout(r,1300))
    R.dmConfig = await cdp.eval('({ isModal: !!document.querySelector(".pay-modal__panel"), title: document.querySelector(".pay-modal__title")?.innerText?.trim()||null, text: (document.querySelector(".pay-modal__panel")?.innerText||"").slice(0,400).replace(/\\n/g," | ") })')
    await cdp.screenshot('docs/refactor-v7/shots/v11-dm-config.png') }
  console.log(JSON.stringify(R, null, 1))
} finally { cdp.close() }
