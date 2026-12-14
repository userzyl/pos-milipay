#!/usr/bin/env node
/**
 * 启动一个供验收脚本专用的 headless Chrome（独立 user-data-dir + 固定调试端口）。
 *
 * 与 `chrome --screenshot` 的区别：那个是一次性进程，无法点击、无法读 DOM。
 * 验收要"真实坐标点击 + 读文本 + 截图"，必须有长驻浏览器，用 CDP 驱动。
 *
 * 用法：node scripts/verify/launch-chrome.mjs  （后台常驻，Ctrl+C 结束）
 */
import { spawn } from 'node:child_process'
import { existsSync, mkdirSync } from 'node:fs'
import { resolve } from 'node:path'

const CANDIDATES = [
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
  'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
]

const binary = CANDIDATES.find((p) => existsSync(p))
if (!binary) {
  console.error('未找到 Chrome/Edge，无法执行真实浏览器验收')
  process.exit(1)
}

const port = Number(process.env.CDP_PORT ?? 9222)
const profile = resolve(process.cwd(), 'docs/refactor-v7/.chrome-cdp')
mkdirSync(profile, { recursive: true })

const args = [
  '--headless=new',
  '--disable-gpu',
  '--no-sandbox',
  '--disable-dev-shm-usage',
  '--no-first-run',
  '--no-default-browser-check',
  '--disable-extensions',
  '--disable-background-timer-throttling',
  '--disable-renderer-backgrounding',
  '--hide-scrollbars',
  '--force-device-scale-factor=1',
  `--remote-debugging-port=${port}`,
  `--user-data-dir=${profile}`,
  '--window-size=1600,1000',
  'about:blank'
]

console.log(`[chrome] ${binary}`)
console.log(`[chrome] profile ${profile}`)
console.log(`[chrome] cdp http://127.0.0.1:${port}/json/version`)

const child = spawn(binary, args, { stdio: 'ignore', detached: false })
child.on('exit', (code) => {
  console.log(`[chrome] exited ${code}`)
  process.exit(code ?? 0)
})

const shutdown = () => {
  try {
    child.kill()
  } catch {
    /* ignore */
  }
  process.exit(0)
}
process.on('SIGINT', shutdown)
process.on('SIGTERM', shutdown)
