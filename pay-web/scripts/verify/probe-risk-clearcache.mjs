import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.send('Network.setCacheDisabled', { cacheDisabled: true })
  await cdp.send('Network.clearBrowserCache')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3200)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  // SPA 内跳转
  const nav = await cdp.eval(`(async () => {
    const router = document.querySelector('#app').__vue_app__.config.globalProperties.$router;
    await router.push('/admin/risk/rules');
    await new Promise(r=>setTimeout(r,2200));
    return { url: location.pathname, h1:[...document.querySelectorAll('h1')].map(e=>e.innerText.trim()) };
  })()`)
  console.log('导航:', JSON.stringify(nav))
  const det = await cdp.eval('(()=>{const b=[...document.querySelectorAll("#pay-console-content button")].find(x=>x.innerText.trim()==="详情");if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if (det) {
    await cdp.clickAt(det.x, det.y); await new Promise(r=>setTimeout(r,1500))
    const r = await cdp.eval('({ isModal: !!document.querySelector(".pay-modal__panel"), text: (document.querySelector(".pay-modal__panel")?.innerText||"").slice(0,500).replace(/\\n/g," | "), hasUndefined: /undefined/.test(document.querySelector(".pay-modal__panel")?.innerText||"") })')
    console.log(JSON.stringify(r, null, 1))
    await cdp.screenshot('docs/refactor-v7/shots/v11-risk-detail.png')
  } else { console.log('未找到详情按钮') }
} finally { cdp.close() }
