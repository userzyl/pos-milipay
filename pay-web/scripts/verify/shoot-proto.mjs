import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const FO = 'D:/存储区/企业微信存储/WXWork/1688857542927132/Cache/File/2026-12/清源付SaaS平台-AntDesignV6离线原型-全量合规V4.html'
try {
  await cdp.setViewport(1600, 1000)
  await cdp.goto('file:///' + FO.replace(/\\/g, '/'), 4500)
  await cdp.screenshot('docs/refactor-v7/shots/proto-01-home.png')
  console.log('OK home')
} finally { cdp.close() }
