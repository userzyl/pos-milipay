import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2000)
  // 清掉折叠偏好，模拟"首次进入"
  await cdp.eval(`localStorage.removeItem('pos-web:nav-collapsed')`)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/capability', 2600)
  const r = await cdp.eval(`(() => {
    const sider=document.querySelector('.pay-console__sider, aside');
    return { width: Math.round(sider.getBoundingClientRect().width),
      root: document.querySelector('.pay-console').className,
      stored: localStorage.getItem('pos-web:nav-collapsed') };
  })()`)
  console.log('首次进入(已清偏好):', JSON.stringify(r))
  await cdp.screenshot('docs/refactor-v7/shots/v4-capability-fresh.png')
} finally { cdp.close() }
