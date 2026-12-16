import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.eval('localStorage.clear()')
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})

  const probe = async (p, forceFull) => {
    if (forceFull) await cdp.goto('about:blank', 200)
    await cdp.goto('http://127.0.0.1:5299'+p, 1800)
    return cdp.eval(`({ url: location.pathname, h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()) })`)
  }
  for (const [a,bp] of [['/admin/mch','/admin/risk/rules'],['/admin/dm','/admin/risk/holds'],['/admin/route/rules','/admin/open/apps']]) {
    const r1 = await probe(a, true)
    const r2 = await probe(bp, true)
    console.log(`强制整页导航: ${a}=${JSON.stringify(r1.h1)}  |  ${bp}=${JSON.stringify(r2.h1)}`)
  }
  // 对照：不强制整页
  for (const [a,bp] of [['/admin/mch','/admin/risk/rules']]) {
    const r1 = await probe(a, false)
    const r2 = await probe(bp, false)
    console.log(`不强制:       ${a}=${JSON.stringify(r1.h1)}  |  ${bp}=${JSON.stringify(r2.h1)}`)
  }
} finally { cdp.close() }
