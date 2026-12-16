/**
 * 验证「点详情 → 模态弹窗」：截图并断言 dialog 语义存在。
 * 用法：node scripts/verify/shoot-detail-modal.mjs <port> <path> <out>
 */
import { Cdp } from './cdp.mjs'
const [port = '5299', path = '/admin/risk/rules', out = 'docs/refactor-v7/shots/detail-modal.png'] =
  process.argv.slice(2)
const cdp = await Cdp.connect()
try {
  await cdp.goto(`http://127.0.0.1:${port}/admin/login`, 3000)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => { const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录')); if(!x) return null; const r=x.getBoundingClientRect(); return {x:r.x+r.width/2,y:r.y+r.height/2} })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000, label: '登录跳转' })
    await new Promise((r) => setTimeout(r, 1500))
  }
  await cdp.goto(`http://127.0.0.1:${port}${path}`, 2600)
  // 等表格行出现（否则详情按钮还不存在）
  for (let i = 0; i < 15; i++) {
    const rows = await cdp.eval("document.querySelectorAll('#pay-console-content table tbody tr').length")
    if (rows > 0) break
    await new Promise((r) => setTimeout(r, 500))
  }
  await new Promise((r) => setTimeout(r, 800))

  const info = await cdp.eval(`(() => {
    const tr = document.querySelector('#pay-console-content table tbody tr');
    if (!tr) return 'no-tr';
    const b = [...tr.querySelectorAll('button')].find(x => x.innerText.trim() === '详情');
    if (!b) return 'no-btn';
    const r = b.getBoundingClientRect();
    return JSON.stringify({ x: r.x + r.width / 2, y: r.y + r.height / 2 });
  })()`)
  if (!info.startsWith('{')) {
    console.log('FAIL 找不到详情按钮:', info)
    process.exitCode = 1
  } else {
    const p = JSON.parse(info)
    await cdp.clickAt(p.x, p.y)
    await new Promise((r) => setTimeout(r, 1400))
    const isModal = await cdp.eval("!!document.querySelector('[role=dialog][aria-modal=true]')")
    const title = await cdp.eval("(document.querySelector('.pay-modal__title') || {}).innerText || '-'")
    const kvs = await cdp.eval("document.querySelectorAll('.detail-panel__item').length")
    await cdp.screenshot(out)
    console.log(`${isModal ? 'OK' : 'FAIL'} isModal=${isModal} title=${title} kvs=${kvs}  →  ${out}`)
    if (!isModal) process.exitCode = 1
  }
} finally {
  cdp.close()
}
