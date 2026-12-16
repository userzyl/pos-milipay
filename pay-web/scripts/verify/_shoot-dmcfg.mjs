import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2600)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => { const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录')); if(!x) return null; const r=x.getBoundingClientRect(); return {x:r.x+r.width/2,y:r.y+r.height/2} })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1500))
  }
  await cdp.goto('http://127.0.0.1:5299/admin/dm', 3000)
  await new Promise((r) => setTimeout(r, 2800))
  const info = await cdp.eval(`(() => {
    const tr = document.querySelector('#pay-console-content table tbody tr');
    const b = tr && [...tr.querySelectorAll('button')].find(x => x.innerText.trim() === '渠道配置');
    if (!b) return 'no-btn';
    const r = b.getBoundingClientRect();
    return JSON.stringify({ x: r.x + r.width / 2, y: r.y + r.height / 2 });
  })()`)
  if (info.startsWith('{')) {
    const p = JSON.parse(info)
    await cdp.clickAt(p.x, p.y)
    await new Promise((r) => setTimeout(r, 1600))
  }
  await cdp.screenshot('docs/refactor-v7/shots/dm-channel-config.png')
  console.log('OK dm-channel-config.png | modal:', await cdp.eval("!!document.querySelector('[role=dialog]')"))
} finally { cdp.close() }
