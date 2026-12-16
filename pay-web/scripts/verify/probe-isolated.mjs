import { Cdp } from './cdp.mjs'
// 用新开标签页隔离，避免与其他探测脚本共用 tab
const tabResp = await fetch('http://127.0.0.1:9222/json/new?about:blank', { method: 'PUT' })
const tab = await tabResp.json()
console.log('新标签页:', tab.id)
