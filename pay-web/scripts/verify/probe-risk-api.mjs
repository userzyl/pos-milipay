import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3200)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('about:blank',150); await cdp.goto('http://127.0.0.1:5299/admin/risk/rules', 2800)
  // 从组件实例读 detail 的实际结构
  const r = await cdp.eval(`(async () => {
    const det = [...document.querySelectorAll('button')].find(x=>x.innerText.trim()==='详情');
    det.click(); await new Promise(r=>setTimeout(r,1000));
    // 从 DOM 读 detail 面板字段
    const panel = document.querySelector('.pay-modal__panel') || document.querySelector('#pay-console-content');
    const items = [...document.querySelectorAll('.pay-detail-panel__item, .detail-panel__item, dl > div, .kv')].map(e=>e.innerText.trim().replace(/\\s+/g,' ')).slice(0,12);
    return { modalText: (document.querySelector('.pay-modal__panel')?.innerText || '').slice(0,600).replace(/\\n/g,' | ') };
  })()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
