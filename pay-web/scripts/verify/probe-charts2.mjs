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
  await cdp.goto('about:blank',120); await cdp.goto('http://127.0.0.1:5299/admin/', 3200)
  R.home = await cdp.eval(`(() => { const m=document.querySelector('#pay-console-content'); return {
    canvas:m.querySelectorAll('canvas').length, svg:m.querySelectorAll('svg').length,
    lineChart:m.querySelectorAll('.pay-line-chart, [class*=line-chart]').length,
    ring:m.querySelectorAll('.pay-ring').length, bars:m.querySelectorAll('.pay-bars').length,
    sections:[...m.querySelectorAll('h2,h3')].map(e=>e.innerText.trim()).filter(Boolean),
    hasTrend:/趋势/.test(m.innerText), hasSuccess:/成功率/.test(m.innerText)
  } })()`)
  await cdp.screenshot('docs/refactor-v7/shots/v8-home.png')
  console.log(JSON.stringify(R.home, null, 1))
} finally { cdp.close() }
