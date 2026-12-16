import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/channels?tab=capability', 2500)
  const r = await cdp.eval(`(() => [...document.querySelectorAll('.is-active')].map(e => ({
    cls: e.className, tag: e.tagName, text: e.innerText.trim().replace(/\\s+/g,' ').slice(0,40),
    inSidebar: !!e.closest('.pay-console__sider, aside, .pay-console__menu'),
    inTabs: !!e.closest('[class*=tab]')
  })))()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
