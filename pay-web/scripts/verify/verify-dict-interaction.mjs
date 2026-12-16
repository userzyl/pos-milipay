import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const R = {}
const BASE = 'http://127.0.0.1:5299'
const go = async (url, wait = 1800) => {
  await cdp.goto('about:blank', 120)
  await cdp.goto(url, wait)
  await cdp.waitFor('document.body.innerText.length > 200', { timeout: 8000 }).catch(() => {})
}
try {
  await cdp.goto('about:blank', 200)
  await cdp.goto(BASE + '/admin/login', 3000)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(() => {})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('about:blank', 150)
  await cdp.goto(BASE + '/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input', 'PLATFORM', { index: 0 })
  await cdp.typeInto('input', 'admin', { index: 1 })
  await cdp.typeInto('input', 'Mili@2026', { index: 2 })
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if (b) await cdp.clickAt(b.x, b.y)
  await cdp.waitFor('!location.pathname.includes("login")', { timeout: 15000 })

  // 1. 深链：先拿字典页有哪些 type，再带 ?type= 直达
  await go(BASE + '/admin/govern/dicts')
  R.base = await cdp.eval('({ path: location.pathname, h1: document.querySelector("h1")?.innerText.trim(), hasRows: document.querySelectorAll("table tbody tr").length })')

  // 深链：用一个已知类型 code 试（从页面 DOM 里取列表项 data）
  const types = await cdp.eval(`(()=>[...document.querySelectorAll('[data-kind],[data-type],aside li, nav li, [class*=type] li')].map(e=>({k:e.getAttribute('data-kind')||e.getAttribute('data-type'),t:e.innerText.trim().slice(0,20)})).filter(x=>x.k).slice(0,10))()`)
  R.typeSamples = types
  if (types.length) {
    const k = encodeURIComponent(types[0].k)
    await go(BASE + '/admin/govern/dicts?type=' + k)
    R.deeplink = await cdp.eval(`(()=>({ path: location.pathname+location.search, activeLabel: (document.querySelector('[class*=is-active]')?.innerText||'').trim().slice(0,24), hasRows: document.querySelectorAll('table tbody tr').length, not404: !document.body.innerText.includes('页面不存在') }))()`)
  }

  // 2. 确认弹窗：找到删除/停用类危险按钮，点开看是不是 V7 ConfirmDialog 而非 window.confirm
  //    用 CDP 覆盖 window.confirm 计数，若被调用说明没换干净
  await cdp.eval('window.__confirmCalls = 0; window.confirm = function(){ window.__confirmCalls++; return true }')
  const danger = await cdp.eval(`(()=>{
    const btns = [...document.querySelectorAll('button')]
    const x = btns.find(n=>/删除|恢复内置|恢复默认/.test(n.innerText))
    if(!x) return null
    const r=x.getBoundingClientRect(); return {text:x.innerText.trim(),x:r.x+r.width/2,y:r.y+r.height/2}
  })()`)
  R.dangerBtn = danger
  if (danger) {
    await cdp.clickAt(danger.x, danger.y)
    await new Promise(r=>setTimeout(r,400))
    R.confirmDialog = await cdp.eval(`(()=>{
      const d = document.querySelector('.pay-modal__panel, [role=dialog], [class*=confirm]')
      const t = d?.innerText || ''
      return {
        hasV7Dialog: !!d && d.querySelectorAll('button').length>0,
        nativeConfirmCalls: window.__confirmCalls,
        dangerClass: !!document.querySelector('[class*=danger]'),
        hasRiskText: /不可撤销|无法映射|会被清空|历史/.test(document.body.innerText),
        dialogText: t.slice(0, 220)
      }
    })()`)
    await cdp.screenshot('docs/refactor-v7/shots/v14-dict-confirm.png').catch(()=>{})
  }

  console.log(JSON.stringify(R, null, 2))
} finally { cdp.close() }
