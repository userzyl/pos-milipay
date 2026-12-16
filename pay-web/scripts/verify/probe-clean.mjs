import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  // 每次测试先确保在 about:blank 再进登录页
  await cdp.goto('about:blank', 200)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3000)
  const has = await cdp.eval('document.querySelectorAll("input").length')
  console.log('登录页 input 数:', has, '| url:', await cdp.eval('location.pathname'))
} finally { cdp.close() }
