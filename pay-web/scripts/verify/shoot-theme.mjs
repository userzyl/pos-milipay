/**
 * 指定主题截图（验收浅色与深色两套）。
 * 用法：node scripts/verify/shoot-theme.mjs <port> <path> <dark|light> <outfile>
 */
import { Cdp } from './cdp.mjs'
const [port = '5299', path = '/admin/', theme = 'dark', out = 'docs/refactor-v7/shots/theme.png'] =
  process.argv.slice(2)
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
  // 主题已写入 localStorage，先设好再导航，避免首屏闪色影响截图
  await cdp.eval(`localStorage.setItem('pos-web:theme', ${JSON.stringify(theme)})`)
  await cdp.goto(`http://127.0.0.1:${port}${path}`, 2200)
  await cdp.eval(`document.documentElement.dataset.theme = ${JSON.stringify(theme)}`)
  await cdp.waitFor('document.body.innerText.length > 80', { timeout: 10000 })
  await new Promise((r) => setTimeout(r, 400))
  await cdp.screenshot(out)
  console.log('OK', out, 'theme=', await cdp.eval('document.documentElement.dataset.theme'))
} finally {
  cdp.close()
}
