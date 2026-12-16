import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/','/admin/channel/capability']) {
    await cdp.goto('http://127.0.0.1:5299'+p, 2600)
    const r = await cdp.eval(`(() => {
      const sider = document.querySelector('.pay-console__sider, aside');
      const cs = sider ? getComputedStyle(sider) : null;
      const root = document.querySelector('.pay-console');
      return { path: location.pathname,
        siderWidth: cs ? Math.round(sider.getBoundingClientRect().width) : null,
        siderDisplay: cs?.display,
        rootClasses: root?.className,
        l1Count: document.querySelectorAll('.pay-console__level1').length,
        leafCount: document.querySelectorAll('.menu-node__leaf').length,
        labelCount: document.querySelectorAll('.menu-node__label, .pay-console__level1-label').length,
        labelVisible: [...document.querySelectorAll('.menu-node__label')].slice(0,3).map(e=>getComputedStyle(e).display)
      };
    })()`)
    console.log(JSON.stringify(r))
  }
} finally { cdp.close() }
