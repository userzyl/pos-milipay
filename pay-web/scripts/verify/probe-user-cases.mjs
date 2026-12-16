import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.send('Network.enable'); await cdp.send('Network.clearBrowserCache')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 1800)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('about:blank',100)
  await cdp.goto('http://127.0.0.1:5299/admin/risk/rules', 3000)
  const r = await cdp.eval(`(() => {
    const main = document.querySelector('#pay-console-content');
    const txt = main.innerText;
    return {
      hasUndefined: /undefined/.test(txt),
      hasEnabledCode: /\\bENABLED\\b|\\bDISABLED\\b/.test(txt),
      statusCells: [...main.querySelectorAll('table tbody tr')].slice(0,3).map(tr => {
        const tds = [...tr.querySelectorAll('td')];
        return tds.map(td => td.innerText.trim().replace(/\\s+/g,' ')).slice(0,8);
      }),
      bodySnippet: txt.slice(0, 400).replace(/\\n/g, ' | ')
    };
  })()`)
  console.log(JSON.stringify(r, null, 1))
  await cdp.screenshot('docs/refactor-v7/shots/verify-riskrules.png')
} finally { cdp.close() }
