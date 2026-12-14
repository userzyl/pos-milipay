/**
 * 页面截图取证（本地联调用，无第三方依赖）。
 *
 * 通过 Chrome/Edge 的 DevTools 协议直连，注入登录 Cookie 后逐页截图，
 * 用于"登录态真实页面"的视觉验收，补齐自动化测试覆盖不到的观感问题。
 *
 * 用法：
 *   1) 先起一个带调试端口的浏览器：
 *      msedge --headless=new --remote-debugging-port=9333 --user-data-dir=%TEMP%\edge-cdp about:blank
 *   2) node scripts/capture-pages.mjs jobs.json
 *
 * jobs.json：{ "cdpPort": 9333, "groups": [{ "cookie": {"name","value"}, "shots": [{ "url","file","waitMs" }] }] }
 * 说明：只读导航，不执行登录动作、不写业务数据。
 */
import { writeFile } from 'node:fs/promises'
import { readFileSync } from 'node:fs'

const jobFile = process.argv[2]
if (!jobFile) {
    console.error('usage: node scripts/capture-pages.mjs <jobs.json>')
    process.exit(1)
}

const job = JSON.parse(readFileSync(jobFile, 'utf8'))
const port = job.cdpPort ?? 9333
const width = job.width ?? 1440
const height = job.height ?? 900

async function openTarget() {
    const response = await fetch(`http://127.0.0.1:${port}/json/new?about:blank`, { method: 'PUT' })
    if (!response.ok) throw new Error(`cannot open target: ${response.status}`)
    return response.json()
}

function connect(wsUrl) {
    const ws = new WebSocket(wsUrl)
    const pending = new Map()
    const listeners = []
    let seq = 0

    ws.addEventListener('message', (event) => {
        const message = JSON.parse(event.data)
        if (message.id && pending.has(message.id)) {
            const { resolve, reject } = pending.get(message.id)
            pending.delete(message.id)
            if (message.error) reject(new Error(JSON.stringify(message.error)))
            else resolve(message.result)
            return
        }
        for (const listener of listeners) listener(message)
    })

    const ready = new Promise((resolve, reject) => {
        ws.addEventListener('open', () => resolve())
        ws.addEventListener('error', (error) => reject(error))
    })

    const send = (method, params = {}) =>
        new Promise((resolve, reject) => {
            const id = ++seq
            pending.set(id, { resolve, reject })
            ws.send(JSON.stringify({ id, method, params }))
        })

    return { ws, ready, send, on: (fn) => listeners.push(fn) }
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

async function main() {
    const target = await openTarget()
    const client = connect(target.webSocketDebuggerUrl)
    await client.ready

    const loaded = { flag: false }
    client.on((message) => {
        if (message.method === 'Page.loadEventFired') loaded.flag = true
    })

    await client.send('Page.enable')
    await client.send('Network.enable')
    await client.send('Emulation.setDeviceMetricsOverride', {
        width,
        height,
        deviceScaleFactor: 1,
        mobile: false
    })

    for (const group of job.groups) {
        await client.send('Network.clearBrowserCookies')
        if (group.cookie) {
            await client.send('Network.setCookie', {
                name: group.cookie.name,
                value: group.cookie.value,
                domain: '127.0.0.1',
                path: '/',
                httpOnly: true
            })
        }
        for (const shot of group.shots) {
            loaded.flag = false
            await client.send('Page.navigate', { url: shot.url })
            for (let waited = 0; waited < 15000 && !loaded.flag; waited += 200) await sleep(200)
            await sleep(shot.waitMs ?? 2200)
            const result = await client.send('Page.captureScreenshot', { format: 'png' })
            await writeFile(shot.file, Buffer.from(result.data, 'base64'))
            const title = await client.send('Runtime.evaluate', {
                expression: 'document.querySelector("h1")?.innerText ?? document.title',
                returnByValue: true
            })
            console.log(`${shot.file} <= ${shot.url} | h1=${JSON.stringify(title.result?.value)}`)
        }
    }

    client.ws.close()
    const close = await fetch(`http://127.0.0.1:${port}/json/close/${target.id}`)
    await close.text()
}

main().catch((error) => {
    console.error(error)
    process.exit(1)
})
