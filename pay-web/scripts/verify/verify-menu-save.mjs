import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const R = {}
// 自动接受阻塞式 confirm/alert，避免 Input.dispatchMouseEvent 卡死
cdp.ws.addEventListener('message', (event) => {
  try {
    const msg = JSON.parse(event.data)
    if (msg.method === 'Page.javascriptDialogOpening') {
      cdp.send('Page.handleJavaScriptDialog', { accept: true }).catch(() => {})
    }
  } catch {}
})
await cdp.send('Page.enable').catch(() => {})
const go = async (p, wait = 2000) => {
  await cdp.goto('about:blank', 120)
  await cdp.goto('http://127.0.0.1:5299' + p, wait)
  await cdp.waitFor('document.body.innerText.length > 200', { timeout: 8000 }).catch(() => {})
}
// DOM click，避开真实鼠标事件在 confirm 上阻塞
const domClick = (expr) => cdp.eval(`(()=>{const x=${expr};if(!x)return false;x.click();return true})()`)
try {
  await cdp.goto('about:blank', 200)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3000)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(() => {})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('about:blank', 150)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input', 'PLATFORM', { index: 0 })
  await cdp.typeInto('input', 'admin', { index: 1 })
  await cdp.typeInto('input', 'Mili@2026', { index: 2 })
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if (b) await cdp.clickAt(b.x, b.y)
  await cdp.waitFor('!location.pathname.includes("login")', { timeout: 15000 })

  await go('/admin/govern/menu-config', 2200)
  const sig = `(()=>[...document.querySelectorAll('#pay-console-content input[type=checkbox]')].map(c=>c.checked?1:0).join(''))()`
  R.initial = await cdp.eval(sig)
  R.keysBefore = await cdp.eval('Object.keys(localStorage).filter(k=>/menu/i.test(k))')

  // 勾选第一个复选框（DOM click）
  R.clicked = await domClick(`[...document.querySelectorAll('#pay-console-content input[type=checkbox]')][0]`)
  await new Promise(r=>setTimeout(r,200))
  R.afterClick = await cdp.eval(sig)
  R.hasPending = await cdp.eval('/待保存|未保存|变更|项待/.test(document.body.innerText)')

  // 保存配置
  R.saved = await domClick(`[...document.querySelectorAll('button')].find(n=>n.innerText.includes('保存配置'))`)
  await new Promise(r=>setTimeout(r,500))
  R.afterSave = await cdp.eval(sig)

  // 刷新后保持
  await go('/admin/govern/menu-config', 2200)
  R.afterReload = await cdp.eval(sig)
  R.persisted = R.afterReload === R.afterSave
  R.auditKeys = await cdp.eval('Object.keys(localStorage).filter(k=>/menu/i.test(k)).map(k=>[k,(localStorage.getItem(k)||"").slice(0,200)])')

  // 清理：恢复默认 + 确认
  await domClick(`[...document.querySelectorAll('button')].find(n=>n.innerText.includes('恢复默认'))`)
  await new Promise(r=>setTimeout(r,250))
  await domClick(`[...document.querySelectorAll('.pay-modal__panel button, [role=dialog] button')].find(n=>/确定|确认|恢复/.test(n.innerText))`)
  await new Promise(r=>setTimeout(r,300))
  R.afterClean = await cdp.eval(sig)

  console.log(JSON.stringify(R, null, 2))
} finally { cdp.close() }
