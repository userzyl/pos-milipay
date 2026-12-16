/**
 * 单页截图（清侧栏折叠键 + 指定主题），验收用。
 * 用法：node scripts/verify/shoot-page.mjs <port> <path> <dark|light> <outfile>
 */
import { Cdp } from './cdp.mjs'
const [port = '5299', path = '/admin/', theme = 'dark', out = 'docs/refactor-v7/shots/page.png'] =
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
  /*
   * 清掉侧栏折叠偏好：截图脚本复用同一个 Chrome profile，
   * `pos-web:nav-collapsed` 会累积，导致侧栏截成 68px 折叠态被误判为"侧栏坏了"。
   */
  await cdp.eval(
    `localStorage.removeItem('pos-web:nav-collapsed');` +
      `localStorage.removeItem('pos-web:nav-expanded');` +
      `localStorage.setItem('pos-web:theme', ${JSON.stringify(theme)});`
  )
  await cdp.goto(`http://127.0.0.1:${port}${path}`, 2200)
  await cdp.eval(`document.documentElement.dataset.theme = ${JSON.stringify(theme)}`)
  /*
   * 等"真内容"而不是"有文字"：
   * 加载骨架也能让 bodyLen > 80，截图会拿到空白页（实测踩过）。
   * 判定：内容区出现表格行、卡片、明确空态或错误态之一。
   */
  await cdp
    .waitFor(
      `(() => {
        const m = document.querySelector('#pay-console-content');
        if (!m) return false;
        if (m.querySelector('table tbody tr, .pay-data-table__card, .pay-stat-strip')) return true;
        const t = m.innerText;
        return /暂无|没有匹配|无访问权限|加载失败|共 \d+ 条/.test(t) && t.length > 60;
      })()`,
      { timeout: 12000 }
    )
    .catch(() => {})
  await new Promise((r) => setTimeout(r, 500))
  await new Promise((r) => setTimeout(r, 600))
  await cdp.screenshot(out)
  console.log('OK', out)
} finally {
  cdp.close()
}
