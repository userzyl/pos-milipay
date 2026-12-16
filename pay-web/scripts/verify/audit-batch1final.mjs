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

  // 1. 首页图表
  await cdp.goto('about:blank',120)
  await cdp.goto('http://127.0.0.1:5299/admin/', 3200)
  R.home = await cdp.eval(`(() => { const m=document.querySelector('#pay-console-content'); return { canvas:m.querySelectorAll('canvas').length, svg:m.querySelectorAll('svg').length, ring:m.querySelectorAll('.pay-ring').length, bars:m.querySelectorAll('.pay-bars').length, sections:[...m.querySelectorAll('h2,h3')].map(e=>e.innerText.trim()).filter(Boolean).slice(0,8) } })()`)

  // 2. 列表页表格首行位置（判断页面是否过载）
  await cdp.goto('about:blank',120)
  await cdp.goto('http://127.0.0.1:5299/admin/channel/channels', 3200)
  R.channelList = await cdp.eval(`(() => { const tr=document.querySelector('#pay-console-content table tbody tr'); const pag=document.querySelector('.pay-table-pager, [class*=pager]'); return { firstRowY: tr?Math.round(tr.getBoundingClientRect().top):null, hasPager: !!pag, pagerText: pag?pag.innerText.trim().replace(/\\s+/g,' ').slice(0,40):null, hasSearch: !!document.querySelector('#pay-console-content input[type=search], #pay-console-content input[placeholder*=搜索], #pay-console-content input[placeholder*=关键]') } })()`)

  // 3. 二级页面是否改弹窗
  await cdp.goto('about:blank',120)
  await cdp.goto('http://127.0.0.1:5299/admin/risk/rules', 2800)
  const det = await cdp.eval('(()=>{const b=[...document.querySelectorAll("button")].find(x=>x.innerText.trim()==="详情");if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if (det) {
    await cdp.clickAt(det.x, det.y)
    await new Promise(r=>setTimeout(r,1200))
    R.riskDetail = await cdp.eval(`({ isModal: !!document.querySelector('.pay-modal__panel'), url: location.pathname, title: document.querySelector('.pay-modal__title')?.innerText?.trim() || null, hasSizeBtn: !!document.querySelector('.pay-modal__size'), hasUndefined: /undefined/.test(document.querySelector('.pay-modal')?.innerText||'') })`)
    await cdp.screenshot('docs/refactor-v7/shots/verify-risk-detail-modal.png')
  }

  // 4. 直连商户渠道配置
  await cdp.goto('about:blank',120)
  await cdp.goto('http://127.0.0.1:5299/admin/dm', 2800)
  R.dm = await cdp.eval(`({ hasChannelConfig: /渠道配置|渠道参数|AppID|密钥|证书/i.test(document.querySelector('#pay-console-content')?.innerText||''), buttons: [...new Set([...document.querySelectorAll('#pay-console-content button')].map(b=>b.innerText.trim()).filter(Boolean))].slice(0,12) })`)

  // 5. 菜单配置页
  await cdp.goto('about:blank',120)
  await cdp.goto('http://127.0.0.1:5299/admin/govern/menu-config', 2800)
  R.menuConfig = await cdp.eval(`({ h1:[...document.querySelectorAll('h1')].map(e=>e.innerText.trim()), hasSwitch: !!document.querySelector('#pay-console-content input[type=checkbox], #pay-console-content [role=switch]'), switchCount: document.querySelectorAll('#pay-console-content input[type=checkbox], #pay-console-content [role=switch]').length })`)

  console.log(JSON.stringify(R, null, 1))
} finally { cdp.close() }
