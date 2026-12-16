import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const FO = 'D:/存储区/企业微信存储/WXWork/1688857542927132/Cache/File/2026-12/清源付SaaS平台-AntDesignV6离线原型-全量合规V4.html'
try {
  await cdp.goto('file:///' + encodeURI(FO.replace(/\\/g,'/')), 4000)
  const r = await cdp.eval('({ title: document.title, bodyLen: document.body.innerText.length, head: document.body.innerText.slice(0,1500) })')
  console.log('TITLE:', r.title, 'LEN:', r.bodyLen)
  console.log('--- 首屏文本 ---')
  console.log(r.head)
  await cdp.screenshot('docs/refactor-v7/shots/proto-home.png')
} finally { cdp.close() }
