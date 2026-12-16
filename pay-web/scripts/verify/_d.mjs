import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
    const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:12000}); await new Promise(r=>setTimeout(r,1200))
  }
  await cdp.setViewport(375, 812)
  await cdp.goto('about:blank', 100)
  await cdp.goto('http://127.0.0.1:5299/admin/channel/list', 2200)
  await new Promise(r=>setTimeout(r,900))
  console.log(await cdp.eval(`(() => {
    const ul = document.querySelector('.pay-data-table__cards');
    const li = document.querySelector('.pay-data-table__card');
    if (!li) return 'NO CARD';
    const su = ul ? getComputedStyle(ul) : null;
    const sl = getComputedStyle(li);
    const field = li.querySelector('.pay-data-table__card-field');
    const sf = field ? getComputedStyle(field) : null;
    return JSON.stringify({
      ul: su ? { listStyle: su.listStyle, listStyleType: su.listStyleType, padding: su.padding, margin: su.margin, display: su.display } : null,
      li: { background: sl.backgroundColor, border: sl.borderTopWidth + ' ' + sl.borderTopStyle + ' ' + sl.borderTopColor, radius: sl.borderRadius, padding: sl.padding, boxShadow: sl.boxShadow.slice(0,40), display: sl.display, gridTemplate: sl.gridTemplateColumns },
      field: sf ? { display: sf.display, flexDir: sf.flexDirection, gap: sf.gap } : null
    }, null, 1);
  })()`))
} finally { cdp.close() }
