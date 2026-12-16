import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  for (const p of ['/admin/channel/integration','/admin/govern/job-definitions']) {
    await cdp.goto('about:blank',120)
    await cdp.goto('http://127.0.0.1:5299'+p, 2800)
    const r = await cdp.eval(`(() => {
      const m = document.querySelector('#pay-console-content');
      const re = /(?:^|[^A-Za-z])([A-Z][A-Z0-9_]{2,})(?![A-Za-z0-9])/g;
      const lines = m.innerText.split('\\n').filter(l => re.test(l)).slice(0, 8);
      return { path: location.pathname, lines, selects: [...m.querySelectorAll('select')].map(s => [...s.options].map(o=>o.text).slice(0,6)) };
    })()`)
    console.log(JSON.stringify(r, null, 1))
  }
} finally { cdp.close() }
