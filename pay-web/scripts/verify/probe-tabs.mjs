import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/channel/capability','/admin/channel/category']) {
    await cdp.goto('http://127.0.0.1:5299'+p, 2200)
    const r = await cdp.eval(`(() => {
      const tabs=[...document.querySelectorAll('[role="tab"], .page-tabs__tab, .pay-tabs__tab')];
      return { path: location.pathname, h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()),
        tabCount: tabs.length,
        tabTexts: tabs.map(t=>t.innerText.trim()).slice(0,12),
        tabParents: [...new Set(tabs.map(t=>t.closest('[class]')?.className||''))].slice(0,4) };
    })()`)
    console.log(JSON.stringify(r,null,1))
  }
} finally { cdp.close() }
