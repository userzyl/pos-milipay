import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const FO = 'D:/存储区/企业微信存储/WXWork/1688857542927132/Cache/File/2026-12/清源付SaaS平台-AntDesignV6离线原型-全量合规V4.html'
try {
  await cdp.goto('file:///' + FO.replace(/\\/g,'/'), 4000)
  const r = await cdp.eval(`(() => {
    const nav = document.querySelector('nav, aside, .sidebar, [class*=sider], [class*=menu]');
    const links = [...document.querySelectorAll('nav a, aside a, [class*=menu] [class*=item], [role=menuitem]')];
    return {
      navFound: !!nav,
      navClass: nav ? nav.className : null,
      linkCount: links.length,
      texts: [...new Set(links.map(a => (a.innerText||'').trim().replace(/\\s+/g,' ')).filter(t => t && t.length < 26))].slice(0, 90)
    };
  })()`)
  console.log('navFound:', r.navFound, '| class:', r.navClass, '| links:', r.linkCount)
  console.log('--- 导航项 ---')
  r.texts.forEach((t, i) => console.log(`  ${i + 1}. ${t}`))
} finally { cdp.close() }
