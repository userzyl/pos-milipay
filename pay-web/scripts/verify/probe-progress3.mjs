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

  // 详情是否弹窗
  await cdp.goto('about:blank',150); await cdp.goto('http://127.0.0.1:5299/admin/risk/rules', 2800)
  const det = await cdp.eval('(()=>{const b=[...document.querySelectorAll("button")].find(x=>x.innerText.trim()==="详情");if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(det){ await cdp.clickAt(det.x,det.y); await new Promise(r=>setTimeout(r,1300))
    R.detailModal = await cdp.eval('({ isModal: !!document.querySelector(".pay-modal__panel"), title: document.querySelector(".pay-modal__title")?.innerText?.trim() || null, url: location.pathname })') }

  // 直连商户渠道配置
  await cdp.goto('about:blank',150); await cdp.goto('http://127.0.0.1:5299/admin/dm', 2800)
  R.dm = await cdp.eval('({ hasChannelConfig: /渠道配置|渠道参数|AppID|密钥|证书|回调/.test(document.querySelector("#pay-console-content")?.innerText||""), btns: [...new Set([...document.querySelectorAll("#pay-console-content button")].map(b=>b.innerText.trim()).filter(t=>t&&t.length<14))].slice(0,12) })')

  // 地区管理
  await cdp.goto('about:blank',150); await cdp.goto('http://127.0.0.1:5299/admin/govern/regions', 2400)
  R.region = await cdp.eval('({ h1:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()) })')

  // 搜索框覆盖：抽查之前缺的几页
  const pages = ['/admin/channel/capability','/admin/channel/status-map','/admin/channel/maintain-window','/admin/channel/allocation','/admin/channel/credentials','/admin/channel/integration','/admin/route/weights','/admin/govern/approvals']
  R.search = {}
  for (const p of pages) {
    await cdp.goto('about:blank',120); await cdp.goto('http://127.0.0.1:5299'+p, 2000)
    R.search[p] = await cdp.eval('({ inputs: document.querySelectorAll("#pay-console-content input").length, selects: document.querySelectorAll("#pay-console-content select").length })')
  }
  console.log(JSON.stringify(R, null, 1))
} finally { cdp.close() }
