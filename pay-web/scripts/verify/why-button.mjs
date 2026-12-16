import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3000)
  const r = await cdp.eval(`(() => {
    const btn = document.querySelector('.button');
    if (!btn) return { noButton: true, allButtons: [...document.querySelectorAll('button')].map(b=>b.className) };
    // 找出所有匹配 .button 的规则
    const matched = [];
    for (const s of document.styleSheets) {
      try {
        for (const rule of s.cssRules) {
          if (rule.selectorText && rule.selectorText.split(',').some(x => x.trim() === '.button')) {
            matched.push({ sheet: s.href || 'inline', css: rule.cssText.slice(0, 200) });
          }
        }
      } catch {}
    }
    const cs = getComputedStyle(btn);
    return {
      className: btn.className,
      matchedRules: matched.length,
      matched,
      computed: { height: cs.height, display: cs.display, bg: cs.backgroundColor, radius: cs.borderRadius, font: cs.fontSize }
    };
  })()`)
  console.log(JSON.stringify(r, null, 1))
} finally { cdp.close() }
