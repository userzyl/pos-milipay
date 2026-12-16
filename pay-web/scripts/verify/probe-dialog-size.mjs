/** 验证弹窗尺寸切换：标准 / 宽 / 全屏 三档 + 持久化 + 小屏隐藏。 */
import { Cdp } from './cdp.mjs'
const PORT = process.argv[2] ?? '5299'
const cdp = await Cdp.connect()
const login = async () => {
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
}
const openDrawer = async () => {
  const b = await cdp.eval(`(() => {
    const bs=[...document.querySelectorAll('#pay-console-content button')];
    const i=bs.findIndex(x=>x.innerText.trim()==='新建渠道');
    if(i<0) return null;
    const r=bs[i].getBoundingClientRect();
    return {x:r.x+r.width/2, y:r.y+r.height/2};
  })()`)
  if (!b) throw new Error('找不到「新建渠道」按钮')
  await cdp.clickAt(b.x, b.y)
  await cdp.waitFor(`!!document.querySelector('.pay-modal__panel')`, { timeout: 6000 })
  await new Promise((r) => setTimeout(r, 400))
}
const measure = () => cdp.eval(`(() => {
  const p = document.querySelector('.pay-modal__panel');
  const btn = document.querySelector('[data-dialog-size]');
  const toggle = document.querySelector('.pay-modal__size');
  if (!p) return { error: 'no panel' };
  const r = p.getBoundingClientRect();
  return {
    size: btn ? btn.getAttribute('data-dialog-size') : null,
    width: Math.round(r.width),
    height: Math.round(r.height),
    vw: window.innerWidth,
    vh: window.innerHeight,
    ratio: +(r.width / window.innerWidth).toFixed(3),
    radius: getComputedStyle(p).borderRadius,
    hasToggle: !!toggle,
    toggleLabel: toggle ? toggle.getAttribute('aria-label') : null,
    pressed: toggle ? toggle.getAttribute('aria-pressed') : null
  };
})()`)

let fail = 0
const check = (name, ok, detail) => {
  if (!ok) fail += 1
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${detail ? '  ← ' + detail : ''}`)
}

try {
  await login()
  await cdp.eval(`localStorage.removeItem('pos-web:dialog-size')`)
  await cdp.goto('about:blank', 100)
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/channel/list`, 2000)
  await new Promise((r) => setTimeout(r, 700))
  await openDrawer()

  const s1 = await measure()
  check('抽屉有尺寸切换控件', s1.hasToggle, s1.toggleLabel ?? '')
  check('默认档位为 standard', s1.size === 'standard', `size=${s1.size} ${s1.width}px / vw ${s1.vw}`)

  // → 宽
  await cdp.eval(`document.querySelector('.pay-modal__size').click()`)
  await new Promise((r) => setTimeout(r, 350))
  const s2 = await measure()
  check('切到 wide 后宽度 ≈ 90vw', s2.size === 'wide' && Math.abs(s2.width - s2.vw * 0.9) < 30, `${s2.width}px / ${Math.round(s2.vw * 0.9)}px`)

  // → 全屏
  await cdp.eval(`document.querySelector('.pay-modal__size').click()`)
  await new Promise((r) => setTimeout(r, 350))
  const s3 = await measure()
  check('切到 full 后铺满视口宽', s3.size === 'full' && Math.abs(s3.width - s3.vw) < 4, `${s3.width}px / vw ${s3.vw}`)
  check('切到 full 后铺满视口高', Math.abs(s3.height - s3.vh) < 4, `${s3.height}px / vh ${s3.vh}`)
  check('full 态无圆角', s3.radius === '0px' || s3.radius === '0px 0px 0px 0px', s3.radius)
  check('full 态 aria-pressed=true', s3.pressed === 'true', String(s3.pressed))

  // 持久化：关闭后重开，应回 standard（full 是临时态）
  await cdp.eval(`document.querySelector('.pay-modal__close').click()`)
  await new Promise((r) => setTimeout(r, 500))
  await openDrawer()
  const s4 = await measure()
  check('关闭后重开不残留 full', s4.size === 'standard', `size=${s4.size}`)

  // 宽态应被记住
  await cdp.eval(`document.querySelector('.pay-modal__size').click()`)
  await new Promise((r) => setTimeout(r, 250))
  await cdp.eval(`document.querySelector('.pay-modal__close').click()`)
  await new Promise((r) => setTimeout(r, 450))
  await openDrawer()
  const s5 = await measure()
  check('「宽」被记住并在下次沿用', s5.size === 'wide', `size=${s5.size}`)
  const stored = await cdp.eval(`localStorage.getItem('pos-web:dialog-size')`)
  check('尺寸已写入 localStorage', stored === 'wide', String(stored))

  // 小屏隐藏
  await cdp.eval(`document.querySelector('.pay-modal__close')?.click()`)
  await cdp.send('Emulation.setDeviceMetricsOverride', { width: 480, height: 900, deviceScaleFactor: 1, mobile: true })
  await new Promise((r) => setTimeout(r, 400))
  await openDrawer()
  const s6 = await measure()
  check('小屏(480)隐藏尺寸按钮', s6.hasToggle === false, `hasToggle=${s6.hasToggle}`)
  check('小屏弹窗自适应宽度', s6.width <= s6.vw + 1, `${s6.width}px / vw ${s6.vw}`)
  await cdp.send('Emulation.clearDeviceMetricsOverride')
} finally {
  cdp.close()
}
console.log('')
console.log(fail === 0 ? '全部通过' : `${fail} 项失败`)
process.exitCode = fail ? 1 : 0
