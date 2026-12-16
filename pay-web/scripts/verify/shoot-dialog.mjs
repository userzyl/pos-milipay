/** 截弹窗三档尺寸：standard / wide / full。用法：node shoot-dialog.mjs <port> <size> <out> */
import { Cdp } from './cdp.mjs'
const [PORT = '5299', SIZE = 'standard', OUT = 'docs/refactor-v7/shots/dialog.png'] = process.argv.slice(2)
const cdp = await Cdp.connect()
try {
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/login`, 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => {const bs=[...document.querySelectorAll('button')];const i=bs.findIndex(x=>x.innerText.includes('登录'));if(i<0)return null;const r=bs[i].getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1200))
  }
  // 预置尺寸偏好，避免循环点击造成的不确定性
  await cdp.eval(`localStorage.setItem('pos-web:dialog-size', ${JSON.stringify(SIZE)})`)
  await cdp.goto('about:blank', 100)
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/channel/list`, 2000)
  await new Promise((r) => setTimeout(r, 700))
  const b = await cdp.eval(`(() => {
    const bs=[...document.querySelectorAll('#pay-console-content button')];
    const i=bs.findIndex(x=>x.innerText.trim()==='新建渠道');
    if(i<0) return null;
    const r=bs[i].getBoundingClientRect();
    return {x:r.x+r.width/2, y:r.y+r.height/2};
  })()`)
  if (!b) throw new Error('找不到新建渠道')
  await cdp.clickAt(b.x, b.y)
  await cdp.waitFor(`!!document.querySelector('.pay-modal__panel')`, { timeout: 6000 })
  await new Promise((r) => setTimeout(r, 700))
  await cdp.screenshot(OUT)
  console.log('OK', OUT, await cdp.eval(`document.querySelector('[data-dialog-size]').dataset.dialogSize`))
} finally { cdp.close() }
