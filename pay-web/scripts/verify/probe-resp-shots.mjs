import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const [w,h,n] of [[1366,768,'1366'],[1024,768,'1024'],[820,1024,'820'],[375,812,'375']]) {
    await cdp.setViewport(w,h)
    await cdp.goto('about:blank',120)
    await cdp.goto('http://127.0.0.1:5299/admin/channel/channels', 2600)
    const r = await cdp.eval('({ cols: document.querySelectorAll("#pay-console-content table thead th").length, cards: document.querySelectorAll("#pay-console-content .pay-data-table__card, #pay-console-content .is-card").length, hasTable: !!document.querySelector("#pay-console-content table"), overflow: document.documentElement.scrollWidth - innerWidth, sidebar: document.querySelector(".pay-console")?.className })')
    console.log(n, JSON.stringify(r))
    await cdp.screenshot(`docs/refactor-v7/shots/ui-resp-${n}.png`)
  }
  await cdp.setViewport(1600,1000)
} finally { cdp.close() }
