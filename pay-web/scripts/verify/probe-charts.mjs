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
  await cdp.goto('http://127.0.0.1:5299/admin/', 3000)
  const r = await cdp.eval(`(() => {
    const main = document.querySelector('#pay-console-content');
    return {
      canvas: main.querySelectorAll('canvas').length,
      svg: main.querySelectorAll('svg').length,
      ring: main.querySelectorAll('.pay-ring').length,
      bars: main.querySelectorAll('.pay-bars').length,
      hero: main.querySelectorAll('.pay-hero, .pay-stat-strip').length,
      sections: [...main.querySelectorAll('h2,h3')].map(e=>e.innerText.trim()).filter(Boolean).slice(0,10),
      hasChartWord: /图表|趋势|分布|走势/.test(main.innerText)
    };
  })()`)
  console.log(JSON.stringify(r,null,1))
  await cdp.screenshot('docs/refactor-v7/shots/cur-home.png')
} finally { cdp.close() }
