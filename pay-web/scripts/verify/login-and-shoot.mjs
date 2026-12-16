/**
 * 登录并截取指定页（给用户看真实样式）。
 * 用法：node scripts/verify/login-and-shoot.mjs <port> <path> <outfile>
 */
import { Cdp } from './cdp.mjs'
const [port = '5299', path = '/admin/', out = 'docs/refactor-v7/shots/v7-page.png'] = process.argv.slice(2)
const cdp = await Cdp.connect()
try {
  await cdp.goto(`http://127.0.0.1:${port}/admin/login`, 3000)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const btns = await cdp.eval(`(() => {
      const b=[...document.querySelectorAll('button')];
      const i=b.findIndex(x=>x.innerText.includes('登录'));
      if(i<0) return null;
      const r=b[i].getBoundingClientRect();
      return {x:r.x+r.width/2,y:r.y+r.height/2};
    })()`)
    if (btns) await cdp.clickAt(btns.x, btns.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000, label: '登录跳转' })
    await new Promise((r) => setTimeout(r, 1500))
  }
  await cdp.goto(`http://127.0.0.1:${port}${path}`, 2200)
  await cdp.waitFor('document.body.innerText.length > 80', { timeout: 10000, label: '页面内容' })
  await cdp.screenshot(out)
  console.log('OK', out, 'bodyLen=', await cdp.eval('document.body.innerText.length'))
  if (cdp.pageErrors.length) console.log('pageErrors:', cdp.pageErrors.slice(0, 3))
} finally {
  cdp.close()
}
