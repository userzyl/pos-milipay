#!/usr/bin/env node
/**
 * 本地 4G 冷缓存首屏探针（P3-13 / F13 §6.1）。
 *
 * 用 Chrome CDP（无第三方依赖）采集：LCP / CLS / FCP / TBT 近似 / 事件耗时近似、
 * 资源请求数、CSP 控制台违规、失败请求。口径：
 * - 缓存：全新 user-data-dir + Network.setCacheDisabled + clearBrowserCache（冷缓存）；
 * - 网络：1.6 Mbps 下行 / 750 kbps 上行 / 150 ms RTT（Lighthouse Mobile Slow-4G 同参）；
 * - CPU：4x 降速（Lighthouse mobile 默认）。
 *
 * 注意：这是**本地 nginx + Docker** 的等效测量，不是 staging 实测；
 * 文档结论仍按 F13「LCP/CLS/INP 待 staging 实测」执行，不得写「已达标」。
 * INP 为事件耗时近似（Event Timing duration），不是字段 INP。
 *
 * 用法：node scripts/perf-probe.mjs [--url http://127.0.0.1:18088/admin/login] [--out perf.json]
 */
import { spawn } from 'node:child_process'
import { existsSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

const CHROME_CANDIDATES = [
    'C:/Program Files/Google/Chrome/Application/chrome.exe',
    'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
    '/usr/bin/google-chrome',
    '/usr/bin/chromium'
]
const chromePath = CHROME_CANDIDATES.find((p) => existsSync(p))
if (!chromePath) {
    console.error('未找到 Chrome，可设置 CHROME_PATH 环境变量')
    process.exit(2)
}

const args = process.argv.slice(2)
const url = args.includes('--url')
    ? args[args.indexOf('--url') + 1]
    : 'http://127.0.0.1:18088/admin/login'
const outPath = args.includes('--out') ? resolve(args[args.indexOf('--out') + 1]) : null

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const port = 9333
const profile = mkdtempSync(join(tmpdir(), 'pos-perf-'))

const chrome = spawn(
    chromePath,
    [
        '--headless=new',
        `--remote-debugging-port=${port}`,
        '--remote-allow-origins=*',
        `--user-data-dir=${profile}`,
        '--no-first-run',
        '--no-default-browser-check',
        '--disable-gpu',
        '--no-proxy-server',
        'about:blank'
    ],
    { stdio: 'ignore', windowsHide: true }
)

async function waitForChrome() {
    for (let i = 0; i < 100; i++) {
        try {
            const r = await fetch(`http://127.0.0.1:${port}/json/version`)
            if (r.ok) return
        } catch {
            /* not ready */
        }
        await sleep(100)
    }
    throw new Error('Chrome 调试端口未就绪')
}

class Cdp {
    constructor(ws) {
        this.ws = ws
        this.id = 0
        this.pending = new Map()
        this.listeners = new Map()
        ws.addEventListener('message', (ev) => {
            const msg = JSON.parse(ev.data)
            if (msg.id && this.pending.has(msg.id)) {
                const { resolve: res, reject } = this.pending.get(msg.id)
                this.pending.delete(msg.id)
                if (msg.error) reject(new Error(`${msg.error.message} (${msg.error.code})`))
                else res(msg.result)
            } else if (msg.method) {
                for (const fn of this.listeners.get(msg.method) ?? []) fn(msg.params)
            }
        })
    }
    send(method, params = {}) {
        const id = ++this.id
        this.ws.send(JSON.stringify({ id, method, params }))
        return new Promise((res, reject) => this.pending.set(id, { resolve: res, reject }))
    }
    on(method, fn) {
        const list = this.listeners.get(method) ?? []
        list.push(fn)
        this.listeners.set(method, list)
    }
}

const INIT_SCRIPT = `(() => {
  window.__vitals = { lcp: 0, cls: 0, fcp: 0, tbt: 0, longTasks: 0, events: [] };
  try {
    new PerformanceObserver((l) => { for (const e of l.getEntries()) window.__vitals.lcp = e.startTime; })
      .observe({ type: 'largest-contentful-paint', buffered: true });
    new PerformanceObserver((l) => { for (const e of l.getEntries()) if (!e.hadRecentInput) window.__vitals.cls += e.value; })
      .observe({ type: 'layout-shift', buffered: true });
    new PerformanceObserver((l) => { for (const e of l.getEntries()) { const over = e.duration - 50; if (over > 0) { window.__vitals.tbt += over; window.__vitals.longTasks++; } } })
      .observe({ type: 'longtask', buffered: true });
    new PerformanceObserver((l) => { for (const e of l.getEntries()) window.__vitals.events.push({ name: e.name, duration: Math.round(e.duration) }); })
      .observe({ type: 'event', buffered: true, durationThreshold: 16 });
    new PerformanceObserver((l) => { for (const e of l.getEntries()) if (e.name === 'first-contentful-paint') window.__vitals.fcp = e.startTime; })
      .observe({ type: 'paint', buffered: true });
  } catch (e) {}
})();`

try {
    await waitForChrome()
    const targets = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json()
    let page = targets.find((t) => t.type === 'page')
    if (!page) {
        // Chrome 158 headless 不再默认暴露 about:blank 页目标，需要显式创建（PUT）。
        const created = await fetch(`http://127.0.0.1:${port}/json/new?about:blank`, {
            method: 'PUT'
        })
        if (!created.ok) throw new Error(`创建页面目标失败：${created.status}`)
        page = await created.json()
    }
    const ws = new WebSocket(page.webSocketDebuggerUrl)
    await new Promise((res, rej) => {
        ws.addEventListener('open', res, { once: true })
        ws.addEventListener('error', rej, { once: true })
    })
    const cdp = new Cdp(ws)

    const cspViolations = []
    const failed = []
    cdp.on('Log.entryAdded', ({ entry }) => {
        if (/content security policy|refused to (execute|apply|load)/i.test(entry.text))
            cspViolations.push(entry.text)
    })
    cdp.on('Runtime.consoleAPICalled', ({ type, args: cargs }) => {
        if (type === 'error') {
            const text = cargs.map((a) => a.value ?? a.description ?? '').join(' ')
            if (/content security policy|refused to (execute|apply|load)/i.test(text))
                cspViolations.push(text)
        }
    })
    cdp.on('Network.loadingFailed', ({ errorText, requestId, blockedReason }) => {
        failed.push({ requestId, errorText, blockedReason })
    })
    cdp.on('Network.responseReceived', ({ response, type }) => {
        if (response.status >= 400)
            failed.push({ type, url: response.url, status: response.status })
    })

    await cdp.send('Page.enable')
    await cdp.send('Runtime.enable')
    await cdp.send('Log.enable')
    await cdp.send('Network.enable')
    await cdp.send('Performance.enable')
    await cdp.send('Network.setCacheDisabled', { cacheDisabled: true })
    await cdp.send('Network.clearBrowserCache')
    await cdp.send('Emulation.setDeviceMetricsOverride', {
        width: 412,
        height: 915,
        deviceScaleFactor: 1.75,
        mobile: true
    })
    await cdp.send('Emulation.setCPUThrottlingRate', { rate: 4 })
    await cdp.send('Network.emulateNetworkConditions', {
        offline: false,
        latency: 150,
        downloadThroughput: (1.6 * 1024 * 1024) / 8,
        uploadThroughput: (750 * 1024) / 8,
        connectionType: 'cellular4g'
    })
    await cdp.send('Page.addScriptToEvaluateOnNewDocument', { source: INIT_SCRIPT })

    const loaded = new Promise((res) => cdp.on('Page.loadEventFired', res))
    const started = Date.now()
    await cdp.send('Page.navigate', { url })
    await loaded
    const loadMs = Date.now() - started
    await sleep(5000)

    // 交互近似：点第一个输入框并输入，供 Event Timing 采样（不是字段 INP）。
    let rect = null
    try {
        const r = await cdp.send('Runtime.evaluate', {
            expression: `(() => { const el = document.querySelector('input,button'); if (!el) return null; const b = el.getBoundingClientRect(); return { x: b.x + b.width / 2, y: b.y + b.height / 2 }; })()`,
            returnByValue: true
        })
        rect = r.result.value
    } catch {
        /* ignore */
    }
    if (rect) {
        for (const type of ['mousePressed', 'mouseReleased']) {
            await cdp.send('Input.dispatchMouseEvent', {
                type,
                x: rect.x,
                y: rect.y,
                button: 'left',
                clickCount: 1
            })
        }
        await cdp.send('Input.insertText', { text: 'probe' })
        await sleep(800)
    }

    const vitals = await cdp.send('Runtime.evaluate', {
        expression: `JSON.stringify({ v: window.__vitals, title: document.title, bodyText: document.body ? document.body.innerText.length : 0, appChildren: document.querySelector('#app') ? document.querySelector('#app').children.length : -1, nav: performance.getEntriesByType('navigation')[0] ? { domContentLoaded: Math.round(performance.getEntriesByType('navigation')[0].domContentLoadedEventEnd), load: Math.round(performance.getEntriesByType('navigation')[0].loadEventEnd) } : null, resources: performance.getEntriesByType('resource').length, transfer: performance.getEntriesByType('resource').reduce((s, r) => s + (r.transferSize || 0), 0) })`,
        returnByValue: true
    })
    const data = JSON.parse(vitals.result.value)
    const evDurations = data.v.events.map((e) => e.duration).sort((a, b) => a - b)
    const p98 = evDurations.length
        ? evDurations[Math.min(evDurations.length - 1, Math.ceil(evDurations.length * 0.98) - 1)]
        : 0

    const report = {
        url,
        measured_at: new Date().toISOString(),
        profile: 'local-nginx-docker (NOT staging)',
        throttling: {
            network: '1.6Mbps down / 750kbps up / 150ms RTT',
            cpu: '4x',
            cache: 'cold (fresh profile + cacheDisabled)'
        },
        lcp_ms: Math.round(data.v.lcp),
        cls: Number(data.v.cls.toFixed(4)),
        fcp_ms: Math.round(data.v.fcp),
        tbt_ms: Math.round(data.v.tbt),
        long_tasks: data.v.longTasks,
        inp_proxy_ms: p98,
        interaction_events: data.v.events,
        load_ms: loadMs,
        nav: data.nav,
        resource_count: data.resources,
        resource_transfer_bytes: data.transfer,
        title: data.title,
        body_text_length: data.bodyText,
        app_children: data.appChildren,
        csp_violations: cspViolations,
        failed_requests: failed
    }
    console.log(JSON.stringify(report, null, 2))
    if (outPath) writeFileSync(outPath, `${JSON.stringify(report, null, 2)}\n`, 'utf8')
    ws.close()
} finally {
    chrome.kill()
    try {
        rmSync(profile, { recursive: true, force: true })
    } catch {
        /* ignore */
    }
}
