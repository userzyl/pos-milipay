import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/','/admin/channel/channels','/admin/channel/list','/admin/channel/capability','/admin/risk/lists']) {
    await cdp.goto('http://127.0.0.1:5299'+p, 2500)
    const r = await cdp.eval(`(() => ({
      url: location.pathname,
      h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()),
      ths: [...document.querySelectorAll('table thead th')].map(e=>e.innerText.trim()).slice(0,5),
      head: document.body.innerText.slice(0,120).replace(/\\n/g,' | ')
    }))()`)
    console.log(JSON.stringify(r))
  }
} finally { cdp.close() }
