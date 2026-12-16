import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0})
  await cdp.typeInto('input','admin',{index:1})
  await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y)
  await cdp.waitFor('!location.pathname.includes("login")',{timeout:12000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/channels', 2500)

  const info = await cdp.eval(`(() => {
    const pick = (sel) => {
      const el = document.querySelector(sel);
      if (!el) return { sel, found: false };
      const s = getComputedStyle(el);
      return { sel, found: true,
        bg: s.backgroundColor, color: s.color, border: s.borderTopWidth+' '+s.borderTopColor,
        radius: s.borderRadius, pad: s.padding, h: Math.round(el.getBoundingClientRect().height),
        font: s.fontSize+'/'+s.fontWeight, shadow: s.boxShadow.slice(0,60), display: s.display };
    };
    return {
      theme: document.documentElement.dataset.theme,
      end: document.documentElement.dataset.end,
      bodyBg: getComputedStyle(document.body).backgroundColor,
      htmlClass: document.documentElement.className,
      items: ['.pay-stat-strip','.pay-stat-strip__item','.pay-tabs','.pay-tabs__tab','.pay-tabs__tab.is-active','.pay-data-table','.pay-data-table__table th','.pay-data-table__table td','.button','.pay-query-form','.pay-console__sider','.pay-console__header'].map(pick)
    };
  })()`)
  console.log(JSON.stringify(info,null,1))
} finally { cdp.close() }
