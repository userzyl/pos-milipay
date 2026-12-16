import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.eval('localStorage.clear()')
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  const routes = await cdp.eval(`(() => {
    const r = document.querySelector('#app').__vue_app__.config.globalProperties.$router;
    return r.getRoutes().map(x=>x.path).filter(p=>p.includes('saas')||p.includes('govern')).sort();
  })()`)
  console.log('注册的 saas/govern 路由:', JSON.stringify(routes, null, 1))
  for (const target of ['/admin/saas/bills','/admin/govern/approvals']) {
    await cdp.goto('http://127.0.0.1:5299'+target, 2500)
    const r = await cdp.eval(`({ landed: location.pathname, h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()) })`)
    console.log(target, '->', JSON.stringify(r))
  }
} finally { cdp.close() }
