/**
 * 局部放大截图（给用户看真实样式细节）。
 * 用法：node scripts/verify/shoot-clip.mjs <port> <path> <outfile> [x y w h]
 */
import { Cdp } from './cdp.mjs'
const [port = '5299', path = '/admin/', out = 'docs/refactor-v7/shots/clip.png', ...rest] =
  process.argv.slice(2)
const cdp = await Cdp.connect()
try {
  await cdp.goto(`http://127.0.0.1:${port}/admin/login`, 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const btn = await cdp.eval(`(() => {
      const b=[...document.querySelectorAll('button')];
      const i=b.findIndex(x=>x.innerText.includes('登录'));
      if(i<0) return null;
      const r=b[i].getBoundingClientRect();
      return {x:r.x+r.width/2,y:r.y+r.height/2};
    })()`)
    if (btn) await cdp.clickAt(btn.x, btn.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000, label: '登录跳转' })
    await new Promise((r) => setTimeout(r, 1200))
  }
  await cdp.goto(`http://127.0.0.1:${port}${path}`, 2200)
  await cdp.waitFor('document.body.innerText.length > 80', { timeout: 10000, label: '页面内容' })
  const box =
    rest.length === 4
      ? { x: Number(rest[0]), y: Number(rest[1]), width: Number(rest[2]), height: Number(rest[3]), scale: 2 }
      : undefined
  // 用 DevTools 的 clip + 2x 缩放，细节可辨
  const res = await cdp.send('Page.captureScreenshot', {
    format: 'png',
    ...(box ? { clip: { ...box, scale: box.scale } } : {})
  })
  const { writeFileSync, mkdirSync } = await import('node:fs')
  const { resolve } = await import('node:path')
  const abs = resolve(out)
  mkdirSync(resolve(abs, '..'), { recursive: true })
  writeFileSync(abs, Buffer.from(res.data, 'base64'))
  console.log('OK', abs)
} finally {
  cdp.close()
}
