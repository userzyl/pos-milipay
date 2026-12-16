import { Cdp } from './cdp.mjs'
const [page, ...words] = process.argv.slice(2)
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2400)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
    const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }
  await cdp.goto(`http://127.0.0.1:5299${page}`, 2500)
  await new Promise((r) => setTimeout(r, 1200))
  const r = await cdp.eval(`(() => {
    const out = [];
    const walk = document.createTreeWalker(document.querySelector('#pay-console-content') || document.body, NodeFilter.SHOW_TEXT);
    let n;
    while ((n = walk.nextNode())) {
      const t = (n.textContent || '').trim();
      if (!t || !/${words.join('|')}/.test(t)) continue;
      let e = n.parentElement;
      const path = [];
      for (let i = 0; i < 3 && e; i++) { path.push(e.tagName.toLowerCase() + (e.className ? '.' + String(e.className).split(' ')[0] : '')); e = e.parentElement; }
      out.push(t.slice(0, 50) + '  @ ' + path.join(' < '));
    }
    return [...new Set(out)].slice(0, 6);
  })()`)
  console.log(page)
  for (const x of r) console.log('   ' + x)
} finally { cdp.close() }
