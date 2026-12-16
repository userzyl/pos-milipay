import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const R = {}
const go = async (p, wait = 1900) => {
  await cdp.goto('about:blank', 120)
  await cdp.goto('http://127.0.0.1:5299' + p, wait)
  await cdp.waitFor('document.body.innerText.length > 200', { timeout: 8000 }).catch(() => {})
}
try {
  await cdp.goto('about:blank', 200)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3000)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(() => {})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('about:blank', 150)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input', 'PLATFORM', { index: 0 })
  await cdp.typeInto('input', 'admin', { index: 1 })
  await cdp.typeInto('input', 'Mili@2026', { index: 2 })
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if (b) await cdp.clickAt(b.x, b.y)
  await cdp.waitFor('!location.pathname.includes("login")', { timeout: 15000 })

  // 1. 多端菜单配置页
  await go('/admin/govern/menu-config', 2200)
  R.menuConfig = await cdp.eval(`(()=>{
    const t = document.body.innerText
    const sels = [...document.querySelectorAll('select')].map(s=>[...s.options].map(o=>o.text.trim()))
    return {
      not404: !t.includes('页面不存在') && !t.includes('404'),
      h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()),
      hasSP: t.includes('服务商'), hasMCH: t.includes('商户'), hasDM: t.includes('直连'),
      hasSave: [...document.querySelectorAll('button')].some(n=>/保存|授权/.test(n.innerText)),
      checkboxes: document.querySelectorAll('#pay-console-content input[type=checkbox]').length,
      switches: [...document.querySelectorAll('[class*=switch]')].length,
      selects: sels,
      btns: [...new Set([...document.querySelectorAll('#pay-console-content button')].map(b=>b.innerText.trim()).filter(t=>t&&t.length<14))].slice(0,14),
      hasUndefined: t.includes('undefined') || t.includes('[object Object]'),
      head: t.slice(0, 340)
    }
  })()`)
  await cdp.screenshot('docs/refactor-v7/shots/v13-menu-config.png').catch(() => {})

  // 2. 服务商入驻弹窗（点按钮后不跳页）
  await go('/admin/sp', 2200)
  R.onboard = await cdp.eval(`(()=>{
    const t = document.body.innerText
    const btn = [...document.querySelectorAll('button')].find(n=>/服务商入驻|新建服务商|入驻/.test(n.innerText))
    return { path: location.pathname, hasBtn: !!btn, btnText: btn?btn.innerText.trim():null, hasServiceProvider: t.includes('服务商') }
  })()`)
  if (R.onboard.hasBtn) {
    const eb = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>/服务商入驻|新建服务商|入驻/.test(n.innerText));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    await cdp.clickAt(eb.x, eb.y)
    await cdp.waitFor('!!document.querySelector(".pay-modal__panel")', { timeout: 6000 }).catch(() => {})
    R.onboardDialog = await cdp.eval(`(()=>{
      const p = document.querySelector('.pay-modal__panel')
      return p ? {
        pathAfter: location.pathname,
        title: p.querySelector('h1,h2,h3,[class*=title]')?.innerText.trim() ?? null,
        steps: p.innerText.match(/基本信息|资质|结算|签约|完成|入驻信息|渠道/g)?.slice(0,8) ?? [],
        inputs: p.querySelectorAll('input').length,
        hasSizeBtn: !!p.querySelector('.pay-modal__size'),
        text: p.innerText.slice(0, 260)
      } : { opened:false }
    })()`)
    await cdp.screenshot('docs/refactor-v7/shots/v13-onboard-drawer.png').catch(() => {})
  }

  console.log(JSON.stringify(R, null, 2))
} finally { cdp.close() }
