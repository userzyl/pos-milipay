import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/capability', 4000)
  // 点"新增/覆盖场景"看它是否报错，同时读控制台
  const before = cdp.consoleErrors.length
  await cdp.clickSelector('button', {index: 0}).catch(()=>{})
  await new Promise(r=>setTimeout(r,1500))
  const r = await cdp.eval(`(() => ({
    kpi: [...document.querySelectorAll('.pay-stat-strip__number')].map(e=>e.innerText.trim()),
    emptyText: document.querySelector('.pay-page-state')?.innerText?.slice(0,150),
    rowCount: document.querySelectorAll('table tbody tr').length,
    notify: document.body.innerText.match(/失败|错误|异常|无法/g)?.slice(0,5) || []
  }))()`)
  console.log(JSON.stringify(r,null,1))
  console.log('new console errors:', cdp.consoleErrors.slice(before, before+5))
  await cdp.screenshot('docs/refactor-v7/shots/v2-cap-after-click.png')
} finally { cdp.close() }
