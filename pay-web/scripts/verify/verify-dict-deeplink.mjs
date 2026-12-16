import { Cdp } from './cdp.mjs'
const c = await Cdp.connect()
const B = 'http://127.0.0.1:5299'
const go = async (u) => {
  await c.goto('about:blank', 120)
  await c.goto(u, 1900)
  await c.waitFor('document.body.innerText.length > 300', { timeout: 6000 }).catch(() => {})
}
const snap = `(()=>({
  url: location.pathname + location.search,
  active: (document.querySelector('.dicts-types__item.is-active')?.innerText || '').trim().split('\\n').join(' | '),
  rows: document.querySelectorAll('table tbody tr').length,
  not404: !document.body.innerText.includes('页面不存在')
}))()`
try {
  await go(B + '/admin/govern/dicts?type=accessMode')
  const valid = await c.eval(snap)
  await go(B + '/admin/govern/dicts?type=settleMode')
  const invalid = await c.eval(snap)
  console.log(JSON.stringify({ validType: valid, invalidType: invalid }, null, 2))
} finally { c.close() }
