import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0})
  await cdp.typeInto('input','admin',{index:1})
  await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y)
  await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const url of ['/admin/channel/channels', '/admin/channel/channels?tab=capability']) {
    await cdp.goto('http://127.0.0.1:5299'+url, 2500)
    const r = await cdp.eval(`(() => ({
      active: [...document.querySelectorAll('.is-active')].map(e=>e.innerText.trim().replace(/\\s+/g,' ')).filter(Boolean).slice(0,6),
      crumb: [...document.querySelectorAll('.pay-console__crumbs > *')].filter(e=>!e.className.includes('sep')).map(e=>e.innerText.trim())
    }))()`)
    console.log(url, '→ 激活:', JSON.stringify(r.active), '面包屑:', JSON.stringify(r.crumb))
  }
} finally { cdp.close() }
