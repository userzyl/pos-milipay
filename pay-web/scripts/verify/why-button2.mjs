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
  const r = await cdp.eval(`(() => {
    const btn = document.querySelector('.button');
    if (!btn) return { noButton: true, classes: [...document.querySelectorAll('button')].map(b=>b.className).slice(0,8) };
    const matched = [];
    for (const s of document.styleSheets) {
      try { for (const rule of s.cssRules) {
        if (rule.selectorText && rule.selectorText.split(',').some(x => x.trim() === '.button')) matched.push((s.href||'inline')+' :: '+rule.cssText.slice(0,120));
      } } catch {}
    }
    const cs = getComputedStyle(btn);
    return { className: btn.className, matchedCount: matched.length, matched: matched.slice(0,4),
      computed: { height: cs.height, bg: cs.backgroundColor, radius: cs.borderRadius, fontSize: cs.fontSize, border: cs.borderTopWidth } };
  })()`)
  console.log(JSON.stringify(r, null, 1))
} finally { cdp.close() }
