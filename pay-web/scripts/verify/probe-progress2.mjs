import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const R = {}
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})

  // 字典页 / 地区 / 岗位
  for (const [k,p] of [['dict','/admin/govern/dicts'],['post','/admin/govern/posts'],['region','/admin/govern/regions']]) {
    await cdp.goto('about:blank',120); await cdp.goto('http://127.0.0.1:5299'+p, 2400)
    R[k] = await cdp.eval('({ h1:[...document.querySelectorAll("h1")].map(e=>e.innerText.trim()), hasTable: !!document.querySelector("#pay-console-content table") })')
  }
  // 分页 + 搜索
  await cdp.goto('about:blank',120); await cdp.goto('http://127.0.0.1:5299/admin/channel/channels', 2800)
  R.channelList = await cdp.eval('({ hasPager: !!document.querySelector("#pay-console-content .pay-table-pager"), inputs: document.querySelectorAll("#pay-console-content input").length, firstRowY: (()=>{const tr=document.querySelector("#pay-console-content table tbody tr"); return tr?Math.round(tr.getBoundingClientRect().top):null})() })')
  // 详情弹窗
  await cdp.goto('about:blank',120); await cdp.goto('http://127.0.0.1:5299/admin/risk/rules', 2600)
  const det = await cdp.eval('(()=>{const b=[...document.querySelectorAll("button")].find(x=>x.innerText.trim()==="详情");if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(det){ await cdp.clickAt(det.x,det.y); await new Promise(r=>setTimeout(r,1100))
    R.detailModal = await cdp.eval('({ isModal: !!document.querySelector(".pay-modal__panel"), title: document.querySelector(".pay-modal__title")?.innerText?.trim() || null })') }
  // 直连商户渠道配置
  await cdp.goto('about:blank',120); await cdp.goto('http://127.0.0.1:5299/admin/dm', 2600)
  R.dm = await cdp.eval('({ hasChannelConfig: /渠道配置|渠道参数|AppID|密钥|证书/.test(document.querySelector("#pay-console-content")?.innerText||"") })')
  console.log(JSON.stringify(R, null, 1))
} finally { cdp.close() }
