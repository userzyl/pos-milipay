import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3500)
  const r = await cdp.eval(`(() => {
    const sheets = [...document.styleSheets].map(s => s.href || 'inline');
    let hasSurface0 = false, hasButton = false, totalRules = 0;
    for (const s of document.styleSheets) {
      try {
        const rules = s.cssRules;
        totalRules += rules.length;
        for (const r of rules) {
          if (r.cssText && r.cssText.includes('--surface-0')) hasSurface0 = true;
          if (r.selectorText && r.selectorText.includes('.button')) hasButton = true;
        }
      } catch (e) { /* 跨域 */ }
    }
    return { sheets, hasSurface0, hasButton, totalRules,
      rootSurface: getComputedStyle(document.documentElement).getPropertyValue('--surface-0'),
      rootBorder: getComputedStyle(document.documentElement).getPropertyValue('--border') };
  })()`)
  console.log(JSON.stringify(r, null, 1))
} finally { cdp.close() }
