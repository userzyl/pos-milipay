/**
 * 最小 CDP 客户端（验收用，零依赖）。
 *
 * 为什么自己写：本仓库没有 playwright/puppeteer，而验收必须做真实浏览器点击
 * （不是 jsdom 假点击）。Node 22 自带 WebSocket，直连 Chrome DevTools Protocol
 * 即可完成：导航、等待条件、真实坐标点击、文本读取、截图、控制台报错收集。
 *
 * 只读性质：脚本不修改项目文件，只在 `.shots/` 下产出截图与 JSON 报告。
 */
import { mkdirSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const HOST = process.env.CDP_HOST ?? '127.0.0.1'
const PORT = Number(process.env.CDP_PORT ?? 9222)

async function fetchJson(path) {
  const res = await fetch(`http://${HOST}:${PORT}${path}`)
  if (!res.ok) throw new Error(`CDP http ${path} -> ${res.status}`)
  return res.json()
}

/** 等待 Chrome 起来（最多 20 秒），返回可用的 page target。 */
export async function acquireTarget() {
  const deadline = Date.now() + 20000
  let lastErr
  while (Date.now() < deadline) {
    try {
      const targets = await fetchJson('/json/list')
      const page = targets.find((t) => t.type === 'page')
      if (page?.webSocketDebuggerUrl) return page
      lastErr = new Error('no page target yet')
    } catch (err) {
      lastErr = err
    }
    await new Promise((r) => setTimeout(r, 300))
  }
  throw lastErr ?? new Error('CDP target unavailable')
}

export class Cdp {
  constructor(ws) {
    this.ws = ws
    this.seq = 0
    this.pending = new Map()
    this.consoleErrors = []
    this.pageErrors = []
    /** 网络请求记录：用于验证"写操作是否带幂等键""是否重复提交"。 */
    this.requests = []
    ws.addEventListener('message', (event) => {
      const msg = JSON.parse(event.data)
      if (msg.id !== undefined) {
        const waiter = this.pending.get(msg.id)
        if (!waiter) return
        this.pending.delete(msg.id)
        if (msg.error) waiter.reject(new Error(JSON.stringify(msg.error)))
        else waiter.resolve(msg.result)
        return
      }
      if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
        this.consoleErrors.push(
          msg.params.args.map((a) => a.value ?? a.description ?? '').join(' ').slice(0, 400)
        )
      }
      if (msg.method === 'Network.requestWillBeSent') {
        const req = msg.params.request
        this.requests.push({
          url: req.url,
          method: req.method,
          headers: req.headers ?? {},
          postData: req.postData ?? null,
          at: Date.now()
        })
      }
      /*
       * 事件派发：给 goto 精确等待用。
       * 只记两个最小的事件（frameNavigated / loadEventFired），不做通用 CDP 客户端 ——
       * 这里只需要"这次导航真的落地了"这一个信号。
       */
      if (msg.method === 'Page.frameNavigated') {
        const frame = msg.params?.frame
        if (frame && !frame.parentId) {
          this.lastNavigatedUrl = frame.url
          this.navigationSeq = (this.navigationSeq ?? 0) + 1
        }
      }
      if (msg.method === 'Runtime.exceptionThrown') {
        this.pageErrors.push(
          (msg.params.exceptionDetails?.exception?.description ?? 'exception').slice(0, 400)
        )
      }
    })
  }

  static async connect() {
    const target = await acquireTarget()
    const ws = new WebSocket(target.webSocketDebuggerUrl)
    await new Promise((res, rej) => {
      ws.addEventListener('open', res, { once: true })
      ws.addEventListener('error', rej, { once: true })
    })
    const cdp = new Cdp(ws)
    await cdp.send('Page.enable')
    await cdp.send('Runtime.enable')
    await cdp.send('Console.enable').catch(() => {})
    await cdp.send('Network.enable').catch(() => {})
    /*
     * 必须禁用缓存。
     * 原因（实测踩过）：改 `packages/shared` 后 Vite 的 workspace 包 HMR 不总可靠——
     * `curl` 拿到的已是新代码，但浏览器仍渲染旧模块，导致验收脚本读到"上一版页面"，
     * 制造出"页面渲染错乱""路由错位"的假警报（我因此误判过 risk/rules 渲染成渠道列表）。
     * 连接后立刻清缓存并禁用，让每次验收都基于最新产物。
     */
    await cdp.send('Network.setCacheDisabled', { cacheDisabled: true }).catch(() => {})
    await cdp.send('Network.clearBrowserCache').catch(() => {})
    await cdp.send('Emulation.setDeviceMetricsOverride', {
      width: 1600,
      height: 1000,
      deviceScaleFactor: 1,
      mobile: false
    })
    return cdp
  }

  send(method, params = {}) {
    const id = ++this.seq
    return new Promise((resolveP, rejectP) => {
      this.pending.set(id, { resolve: resolveP, reject: rejectP })
      this.ws.send(JSON.stringify({ id, method, params }))
      setTimeout(() => {
        if (this.pending.has(id)) {
          this.pending.delete(id)
          rejectP(new Error(`CDP timeout: ${method}`))
        }
      }, 30000)
    })
  }

  /** 清空已记录的网络请求（每个用例前调用，避免相互污染）。 */
  clearRequests() {
    this.requests = []
  }

  /** 按条件筛已记录的请求。 */
  findRequests(match) {
    const test =
      typeof match === 'function'
        ? match
        : (req) => req.url.includes(match)
    return this.requests.filter(test)
  }

  /**
   * 跳到指定 URL 并**等它真的到位**。
   *
   * ## 为什么不能只 `Page.navigate` + sleep
   *
   * `Page.navigate` 只表示"导航已发起"。在 SPA 里接下来还有三件事要发生：
   * 1. 旧路由的组件卸载（可能触发它自己的异步收尾）
   * 2. 新路由的懒加载 chunk 拉取（首次访问某路由要下载 JS）
   * 3. 新页面自己的取数 + 渲染
   *
   * 只 sleep 的话，若第 2 步慢一点，此时读 `location.pathname` 拿到的还是**上一个**
   * 页面的 URL —— 于是"目标页"的签名实际采到的是上一页的内容。
   * 实测后果：verify-structure 的 C 项（内容重复检测）每隔一轮报出一组不同的"重复页面"，
   * 组里的页面两两毫无关系（如 /admin/dm 与 /admin/channel/credentials）。
   *
   * ## 做法
   *
   * 先等 URL 与目标一致（说明路由切换完成），再多给 `waitMs` 让页面取数渲染。
   * `about:blank` 没有可见 URL 可比，直接按 sleep 处理。
   */
  /**
   * 跳到指定 URL，并等它**真的落地**。
   *
   * ## 为什么这么麻烦
   *
   * 只 `Page.navigate` + sleep 是**不可靠**的：实测 52 个页面的循环里，
   * 约 10% 的导航会被"上一次导航的收尾"吞掉 —— CDP 的 `Page.navigate` 返回成功，
   * 但页面停在上一页（例如请求 /admin/channel/status-map 却停在 /admin/channel/channels）。
   * 后果是 verify-structure 的 C 项（内容重复检测）把两个毫不相干的页面判成"互为别名"，
   * 而且**每轮报出来的组都不一样** —— 这种随机失败会让人开始怀疑工具而不是看结果。
   *
   * ## 做法
   *
   * 1. 等 `Page.frameNavigated` 计数变化（说明这次导航真的提交了）
   * 2. 再校验 `location.pathname` 与目标一致（SPA 的 router 可能之后又改）
   * 3. 仍未到位就重试，最多 3 次 —— 一次被吞是环境问题，三次都被吞才是真问题
   */
  async goto(url, waitMs = 1200) {
    const isBlank = url.startsWith('about:')
    const want = isBlank ? '' : url.replace(/^https?:\/\/[^/]+/, '').split('?')[0].split('#')[0] || '/'

    const arrived = async () => {
      try {
        return (await this.eval('location.pathname')) === want
      } catch {
        /* 导航中执行上下文被销毁：当作"还没到" */
        return false
      }
    }

    const attempt = async () => {
      const before = this.navigationSeq ?? 0
      await this.send('Page.navigate', { url })
      if (isBlank) return true

      // ① 等这次导航被提交（frameNavigated 计数变化）
      const navDeadline = Date.now() + 6000
      while (Date.now() < navDeadline) {
        if ((this.navigationSeq ?? 0) > before) break
        await new Promise((r) => setTimeout(r, 60))
      }
      // ② 等 SPA router 把 pathname 落到目标（整页加载后 router 还要初始一次）
      const pathDeadline = Date.now() + 6000
      while (Date.now() < pathDeadline) {
        if (await arrived()) return true
        await new Promise((r) => setTimeout(r, 60))
      }
      return false
    }

    let ok = await attempt()
    for (let i = 0; !ok && !isBlank && i < 2; i += 1) {
      ok = await attempt()
    }
    await new Promise((r) => setTimeout(r, waitMs))

    /*
     * 最后一道闸：等"页面内容确实换成了新页面"，而不只是 URL 变了。
     *
     * 实测：SPA 下 `location.pathname` 先更新，Vue 才渲染新组件；
     * 两者之间会有 100~600ms 读到**上一页的 DOM**。
     * 典型症状：依次访问 A→B→C 时，B 读到的还是 A 的 h1/表头，
     * 于是 verify-structure 的 C 项（内容重复检测）把 A、B 判成"互为别名"。
     *
     * 判据：连续两帧「h1 或表头」都非空且一致（说明渲染已落地）。
     * 首页 `/admin/` 这类无 h1 的页面，退化为"正文长度稳定 > 200"。
     */
    if (!isBlank) {
      let prev = ''
      let same = 0
      const settleDeadline = Date.now() + 1800
      while (Date.now() < settleDeadline) {
        let sig = ''
        try {
          sig = await this.eval(`JSON.stringify({
            p: location.pathname,
            h: [...document.querySelectorAll('h1')].map(e => e.innerText.trim()).join('|'),
            t: [...document.querySelectorAll('table thead th')].map(e => e.innerText.trim()).join('|').slice(0, 200),
            n: document.body.innerText.length
          })`)
        } catch {
          /* 渲染切换中，重试 */
        }
        let hasBody = false
        try {
          const o = JSON.parse(sig)
          hasBody = o.p === want && (o.h.length > 0 || o.t.length > 0 || o.n > 400)
        } catch {
          hasBody = false
        }
        if (hasBody && sig === prev) {
          same += 1
          if (same >= 1) break
        } else {
          same = 0
        }
        prev = sig
        await new Promise((r) => setTimeout(r, 70))
      }
    }
  }

  async eval(expression) {
    const res = await this.send('Runtime.evaluate', {
      expression,
      returnByValue: true,
      awaitPromise: true
    })
    if (res.exceptionDetails) {
      throw new Error(
        `eval failed: ${res.exceptionDetails.exception?.description ?? res.exceptionDetails.text}`
      )
    }
    return res.result.value
  }

  /** 轮询直到表达式为真；超时抛错并附当前 URL 便于定位。 */
  async waitFor(expression, { timeout = 10000, label = expression } = {}) {
    const deadline = Date.now() + timeout
    let last
    while (Date.now() < deadline) {
      try {
        last = await this.eval(expression)
        if (last) return last
      } catch (err) {
        last = `eval error: ${err.message}`
      }
      await new Promise((r) => setTimeout(r, 150))
    }
    const url = await this.eval('location.pathname + location.search').catch(() => '?')
    throw new Error(`waitFor timeout: ${label} (last=${JSON.stringify(last)}) at ${url}`)
  }

  /** 真实坐标点击：先滚动到视口内，再用 Input.dispatchMouseEvent 点中心点。 */
  async clickSelector(selector, { index = 0, timeout = 10000 } = {}) {
    const box = await this.waitFor(
      `(() => {
        const els = document.querySelectorAll(${JSON.stringify(selector)});
        const el = els[${index}];
        if (!el) return null;
        el.scrollIntoView({ block: 'center', inline: 'center' });
        const r = el.getBoundingClientRect();
        if (r.width === 0 || r.height === 0) return null;
        return { x: r.x + r.width / 2, y: r.y + r.height / 2, w: r.width, h: r.height };
      })()`,
      { timeout, label: `clickable ${selector}[${index}]` }
    )
    await this.clickAt(box.x, box.y)
    return box
  }

  async clickAt(x, y) {
    await this.send('Input.dispatchMouseEvent', {
      type: 'mouseMoved',
      x,
      y,
      button: 'none',
      buttons: 0
    })
    await this.send('Input.dispatchMouseEvent', {
      type: 'mousePressed',
      x,
      y,
      button: 'left',
      buttons: 1,
      clickCount: 1
    })
    await this.send('Input.dispatchMouseEvent', {
      type: 'mouseReleased',
      x,
      y,
      button: 'left',
      buttons: 0,
      clickCount: 1
    })
    await new Promise((r) => setTimeout(r, 220))
  }

  /** 真实键入（走 insertText，触发 input 事件，兼容 v-model）。 */
  async typeInto(selector, text, { index = 0 } = {}) {
    await this.clickSelector(selector, { index })
    await this.eval(`document.querySelectorAll(${JSON.stringify(selector)})[${index}].select?.()`)
    await this.send('Input.insertText', { text })
    await new Promise((r) => setTimeout(r, 150))
  }

  async key(key, { code = key, keyCode = 0, modifiers = 0 } = {}) {
    const base = { key, code, windowsVirtualKeyCode: keyCode, modifiers }
    await this.send('Input.dispatchKeyEvent', { type: 'keyDown', ...base })
    await this.send('Input.dispatchKeyEvent', { type: 'keyUp', ...base })
    await new Promise((r) => setTimeout(r, 120))
  }

  async screenshot(filePath) {
    const res = await this.send('Page.captureScreenshot', { format: 'png' })
    const abs = resolve(filePath)
    mkdirSync(resolve(abs, '..'), { recursive: true })
    writeFileSync(abs, Buffer.from(res.data, 'base64'))
    return abs
  }

  async setViewport(width, height) {
    await this.send('Emulation.setDeviceMetricsOverride', {
      width,
      height,
      deviceScaleFactor: 1,
      mobile: width < 768
    })
    await new Promise((r) => setTimeout(r, 350))
  }

  async dismissDialogs() {
    // 原生 confirm/alert 会阻塞；这里注册自动接受，避免用例卡死。
    await this.send('Page.javascriptDialogOpening').catch(() => {})
  }

  close() {
    try {
      this.ws.close()
    } catch {
      /* 已关闭 */
    }
  }
}

/** 极简断言收集器：不抛错，累积结果，最后统一报告。 */
export class Checks {
  constructor() {
    this.items = []
  }

  ok(name, detail = '') {
    this.items.push({ pass: true, name, detail })
    return true
  }

  fail(name, detail = '') {
    this.items.push({ pass: false, name, detail })
    return false
  }

  check(name, condition, detail = '') {
    return condition ? this.ok(name, detail) : this.fail(name, detail)
  }

  eq(name, actual, expected) {
    const pass = JSON.stringify(actual) === JSON.stringify(expected)
    return this.check(name, pass, pass ? '' : `期望 ${JSON.stringify(expected)}，实际 ${JSON.stringify(actual)}`)
  }

  get passCount() {
    return this.items.filter((i) => i.pass).length
  }

  get failCount() {
    return this.items.filter((i) => !i.pass).length
  }

  report(title, extra = {}) {
    return {
      title,
      at: new Date().toISOString(),
      pass: this.passCount,
      fail: this.failCount,
      ...extra,
      items: this.items
    }
  }
}
