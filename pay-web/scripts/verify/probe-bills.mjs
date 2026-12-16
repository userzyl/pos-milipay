import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.eval('localStorage.clear()')
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const target of ['/admin/saas/bills','/admin/saas/plans','/admin/saas/tenants']) {
    const r = await cdp.eval(`(async () => {
      const router = document.querySelector('#app').__vue_app__.config.globalProperties.$router;
      await router.push('${target}');
      await new Promise(r=>setTimeout(r,900));
      return { requested:'${target}', landed: location.pathname,
        hasRoute: !!router.getRoutes().find(x=>x.path==='${target}'),
        h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()) };
    })()`)
    console.log(JSON.stringify(r))
  }
} finally { cdp.close() }
