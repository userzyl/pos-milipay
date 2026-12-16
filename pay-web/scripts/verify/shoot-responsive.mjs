/** 按断点截渠道列表：1366 / 1024 / 820 / 375。用法：node shoot-responsive.mjs <port> <w> <h> <out> */
import { Cdp } from './cdp.mjs'
const [PORT='5299', W='1366', H='768', OUT='docs/refactor-v7/shots/resp.png'] = process.argv.slice(2)
const cdp = await Cdp.connect()
try {
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/login`, 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => {const bs=[...document.querySelectorAll('button')];const i=bs.findIndex(x=>x.innerText.includes('登录'));if(i<0)return null;const r=bs[i].getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }
  await cdp.eval(`localStorage.removeItem('pos-web:nav-collapsed')`)
  await cdp.setViewport(Number(W), Number(H))
  await cdp.goto('about:blank', 100)
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/channel/list`, 2000)
  await new Promise((r) => setTimeout(r, 900))
  const info = await cdp.eval(`(() => {
    const de = document.documentElement;
    const ths = [...document.querySelectorAll('table thead th')].map(e=>e.innerText.trim());
    const cards = document.querySelectorAll('.pay-data-table__card').length;
    const sidebar = document.querySelector('.pay-console__side');
    return {
      overflow: de.scrollWidth - window.innerWidth,
      ths, thCount: ths.length,
      cards,
      sidebarWidth: sidebar ? Math.round(sidebar.getBoundingClientRect().width) : null,
      sidebarCls: sidebar ? sidebar.className : null
    };
  })()`)
  await cdp.screenshot(OUT)
  console.log(`OK ${OUT}  溢出=${info.overflow} 表头${info.thCount}列 卡片${info.cards} 侧栏${info.sidebarWidth}px`)
  console.log('   表头:', info.ths.join(' | '))
} finally { cdp.close() }
