import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3200)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000, label: '登录表单' }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch (e) {}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2600)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000, label: '登录表单2' })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('about:blank',150)
  await cdp.goto('http://127.0.0.1:5299/admin/govern/dicts', 3000)
  await cdp.waitFor('document.querySelector("#pay-console-content")', { timeout: 8000, label: 'dict content' }).catch(()=>{})
  const r = await cdp.eval(`(() => {
    const m = document.querySelector('#pay-console-content');
    if (!m) return { noContent: true, url: location.href };
    return {
      h1: [...document.querySelectorAll('h1')].map(e=>e.innerText.trim()),
      textLen: m.innerText.length,
      hasAddType: /新增类型/.test(m.innerText),
      hasAddData: /新增数据|新增条目/.test(m.innerText),
      tableRows: m.querySelectorAll('table tbody tr').length,
      buttons: [...new Set([...m.querySelectorAll('button')].map(b=>b.innerText.trim()).filter(t=>t&&t.length<14))].slice(0,16),
      head: m.innerText.slice(0, 260).replace(/\\n/g,' | ')
    };
  })()`)
  console.log(JSON.stringify(r, null, 1))
  await cdp.screenshot('docs/refactor-v7/shots/v9-dict-page.png')
} finally { cdp.close() }
