import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const R = {}
const go = async (p, wait = 1800) => {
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

  // A. 白标文案：页头说明完整、无裸英文 TXT/空变量
  await go('/admin/open/whitelabel')
  R.whitelabel = await cdp.eval(`(()=>{
    const t = document.body.innerText
    const desc = [...document.querySelectorAll('*')].map(e=>(e.getAttribute('description')||'')).find(Boolean) || ''
    return {
      hasFullText: t.includes('只有域名所有人完成验证后才能启用'),
      hasBareTXT: /(?:^|[^\\u4e00-\\u9fa5])TXT(?:记录)?(?:[^\\u4e00-\\u9fa5]|$)/.test(t),
      hasUndefined: t.includes('undefined') || t.includes('[object Object]'),
      pageText: t.slice(0, 260)
    }
  })()`)

  // B. 首页两个新图表面板 + 单测的分母口径
  await go('/admin/', 2200)
  R.charts = await cdp.eval(`(()=>{
    const t = document.body.innerText
    const rate = document.querySelector('.rate')
    const ring = document.querySelector('.todo-ring')
    const bars = rate ? rate.querySelectorAll('[style*="width"], .rate__bar, rect, i').length : 0
    return {
      rateTitle: !!document.querySelector('#workbench-rate-title') && document.querySelector('#workbench-rate-title').innerText.trim(),
      rateBars: bars,
      ringTitle: !!document.querySelector('#workbench-todo-ring-title') && document.querySelector('#workbench-todo-ring-title').innerText.trim(),
      ringSvgs: ring ? ring.querySelectorAll('svg, circle, path').length : 0,
      hasRateText: t.includes('渠道成功率'),
      hasTodoText: t.includes('待办分布'),
      hasUndefined: t.includes('undefined') || t.includes('NaN')
    }
  })()`)

  // C. 直连商户渠道配置：两列等宽栅格 + 无右侧留白 + 字段语义保留
  await go('/admin/dm')
  R.dmConfig = await cdp.eval(`(()=>{
    const t = document.body.innerText
    const btn = [...document.querySelectorAll('button')].find(n=>/渠道配置|配置渠道|接入配置|渠道接入/.test(n.innerText))
    return { hasEntry: !!btn, btnText: btn?btn.innerText.trim():null, bodyHead: t.slice(0, 220) }
  })()`)
  if (R.dmConfig.hasEntry) {
    const eb = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>/渠道配置|配置渠道|接入配置|渠道接入/.test(n.innerText));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    await cdp.clickAt(eb.x, eb.y)
    await cdp.waitFor('!!document.querySelector(".pay-modal__panel") || document.body.innerText.includes("渠道配置 ·")', { timeout: 6000 }).catch(() => {})
    R.dmDialog = await cdp.eval(`(()=>{
      const p = document.querySelector('.pay-modal__panel')
      if(!p) return { opened:false }
      const grid = p.querySelector('.dmcfg__fields, .dmcfg__grid, [class*=grid]')
      const cs = grid ? getComputedStyle(grid) : null
      const t = p.innerText
      return {
        opened: true,
        gridTemplate: cs?cs.gridTemplateColumns:null,
        hasChannel: t.includes('接入渠道'),
        hasVersion: t.includes('接入版本'),
        hasMask: /sk_\\*{2,}/.test(t),
        hasHttps: t.includes('https://'),
        hasUndefined: t.includes('undefined')
      }
    })()`)
    await cdp.screenshot('docs/refactor-v7/shots/v13-dm-config-dialog.png').catch(() => {})
  }

  console.log(JSON.stringify(R, null, 2))
} finally { cdp.close() }
