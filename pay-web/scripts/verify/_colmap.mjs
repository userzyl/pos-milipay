/** 逐页列出：列标题 → 该列出现的英文码。用于确定每列该挂哪本字典。 */
import { Cdp } from './cdp.mjs'
const PAGES = process.argv.slice(2)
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
  for (const p of PAGES) {
    await cdp.goto(`http://127.0.0.1:5299${p}`, 2300)
    await new Promise((r) => setTimeout(r, 800))
    const r = await cdp.eval(`(() => {
      const out = {};
      document.querySelectorAll('#pay-console-content table').forEach((tb) => {
        const heads = [...tb.querySelectorAll('thead th')].map((t) => t.innerText.trim());
        tb.querySelectorAll('tbody tr').forEach((tr) => {
          [...tr.querySelectorAll('td')].forEach((td, i) => {
            const t = td.innerText.trim();
            if (/^[A-Z][A-Z0-9_]{1,20}$/.test(t) && !/^[A-Z]?\\d/.test(t)) {
              const h = heads[i] || ('col' + i);
              (out[h] = out[h] || new Set()).add(t);
            }
          });
        });
      });
      const res = {};
      for (const [k, v] of Object.entries(out)) res[k] = [...v];
      return res;
    })()`)
    console.log(p + '  ' + JSON.stringify(r))
  }
} finally { cdp.close() }
