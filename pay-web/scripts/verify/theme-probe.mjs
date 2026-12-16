/**
 * 实测深/浅两套主题的令牌取值（验收用）。
 * 用法：node scripts/verify/theme-probe.mjs 5299
 */
import { Cdp } from './cdp.mjs'
const port = process.argv[2] ?? '5299'
const cdp = await Cdp.connect()
try {
  await cdp.goto(`http://127.0.0.1:${port}/admin/login`, 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => {
      const btns=[...document.querySelectorAll('button')];
      const i=btns.findIndex(x=>x.innerText.includes('登录'));
      if(i<0) return null;
      const r=btns[i].getBoundingClientRect();
      return {x:r.x+r.width/2,y:r.y+r.height/2};
    })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }
  await cdp.goto(`http://127.0.0.1:${port}/admin/channel/channels`, 2000)

  const read = () =>
    cdp.eval(`(() => {
      const cs = getComputedStyle(document.documentElement);
      const card = document.querySelector('.pay-data-table');
      const th = document.querySelector('.pay-data-table th');
      return {
        theme: document.documentElement.dataset.theme,
        surface0: cs.getPropertyValue('--surface-0').trim(),
        surface1: cs.getPropertyValue('--surface-1').trim(),
        surface2: cs.getPropertyValue('--surface-2').trim(),
        surfaceHead: cs.getPropertyValue('--surface-head').trim(),
        ink1: cs.getPropertyValue('--ink-1').trim(),
        ink3: cs.getPropertyValue('--ink-3').trim(),
        accent: cs.getPropertyValue('--accent').trim(),
        bodyBg: getComputedStyle(document.body).backgroundColor,
        cardBg: card ? getComputedStyle(card).backgroundColor : null,
        thBg: th ? getComputedStyle(th).backgroundColor : null
      };
    })()`)

  console.log('DARK ', JSON.stringify(await read()))
  await cdp.eval(`document.documentElement.dataset.theme = 'light'`)
  await new Promise((r) => setTimeout(r, 500))
  console.log('LIGHT', JSON.stringify(await read()))
} finally {
  cdp.close()
}
