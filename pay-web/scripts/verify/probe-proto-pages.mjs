import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const FO = 'D:/存储区/企业微信存储/WXWork/1688857542927132/Cache/File/2026-12/清源付SaaS平台-AntDesignV6离线原型-全量合规V4.html'
try {
  await cdp.goto('file:///' + FO.replace(/\\/g,'/'), 4000)
  const items = await cdp.eval(`[...document.querySelectorAll('nav a, aside a, [role=menuitem]')].map(a=>({t:(a.innerText||'').trim().replace(/\\s+/g,' '), href:a.getAttribute('href')})).filter(x=>x.t)`)
  console.log('导航项数:', items.length)
  const seen = new Set()
  for (let i = 0; i < items.length; i++) {
    const it = items[i]
    if (seen.has(it.t)) continue
    seen.add(it.t)
    const box = await cdp.eval(`(() => {
      const els = [...document.querySelectorAll('nav a, aside a, [role=menuitem]')];
      const el = els.find(e => (e.innerText||'').trim().replace(/\\s+/g,' ') === ${JSON.stringify(it.t)});
      if (!el) return null;
      const r = el.getBoundingClientRect();
      return { x: r.x + r.width/2, y: r.y + r.height/2 };
    })()`)
    if (!box) continue
    await cdp.clickAt(box.x, box.y)
    await new Promise(r => setTimeout(r, 1100))
    const d = await cdp.eval(`(() => {
      const main = document.querySelector('.ant-layout-content, main, [class*=content]');
      const txt = main ? main.innerText : document.body.innerText;
      const h = [...document.querySelectorAll('h1,h2,h3')].map(e=>e.innerText.trim()).filter(Boolean).slice(0,6);
      const tables = document.querySelectorAll('table').length;
      const charts = document.querySelectorAll('canvas, svg[class*=chart], [class*=chart]').length;
      const btns = [...new Set([...document.querySelectorAll('button')].map(b=>b.innerText.trim()).filter(t=>t&&t.length<18))].slice(0,12);
      return { h, tables, charts, btns, len: txt.length };
    })()`)
    console.log(`\n[${it.t}] 表格${d.tables} 图表${d.charts} 正文${d.len}`)
    console.log('   标题:', JSON.stringify(d.h))
    console.log('   按钮:', JSON.stringify(d.btns))
  }
} finally { cdp.close() }
