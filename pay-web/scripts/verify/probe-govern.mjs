import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.eval(`localStorage.clear()`)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2000)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/govern','/admin/govern/approvals','/admin/govern/logs/operation','/admin/saas/bills']) {
    await cdp.goto('http://127.0.0.1:5299'+p, 2600)
    const r = await cdp.eval(`(() => ({
      url: location.pathname,
      h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()),
      firstThs: [...document.querySelectorAll('table thead th')].slice(0,4).map(e=>e.innerText.trim()),
      crumb: [...document.querySelectorAll('.pay-console__crumbs > *')].filter(e=>!String(e.className).includes('sep')).map(e=>e.innerText.trim())
    }))()`)
    console.log(JSON.stringify(r))
  }
} finally { cdp.close() }
