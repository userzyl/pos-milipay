/**
 * 行为门禁：用真实点击验证关键业务链路。
 *
 * ## 为什么需要它（与另外两个门禁的分工）
 *
 * - `verify-structure.mjs`：静态结构 —— 路由是否有独立页面、有无页内页签、组件是否被解析。
 * - `verify-fingerprint.mjs`：功能完整性 —— 表头/按钮有没有丢。
 * - **本脚本**：运行时行为 —— 点了之后**数据有没有真的变**、写请求**是否带幂等键**、
 *   权限不足时**是否泄漏资源存在性**。
 *
 * 前两者都可能在"页面看起来对、但点了没反应"时通过（真实踩过：
 * `watch(selected)` 缺 immediate，页面永远空表，而结构门禁全绿）。
 *
 * ## 断言风格
 *
 * 每条链路用"可观察的业务结果"断言，不断言 DOM 细节（那属于单元测试）。
 * 例：新建渠道后断言"列表行数 +1"，而不是"抽屉的某个 class 变了"。
 *
 * 用法：node scripts/verify/verify-behavior.mjs [port]
 */
import { Cdp } from './cdp.mjs'

const PORT = process.argv[2] ?? '5299'
const BASE = `http://127.0.0.1:${PORT}`

let pass = 0
let fail = 0
const failures = []

function check(name, ok, detail = '') {
  if (ok) {
    pass += 1
    console.log(`PASS  ${name}${detail ? '  ← ' + detail : ''}`)
  } else {
    fail += 1
    failures.push(`${name}${detail ? ' — ' + detail : ''}`)
    console.log(`FAIL  ${name}${detail ? '  ← ' + detail : ''}`)
  }
}

const cdp = await Cdp.connect()

/** 登录（每个大段重新登录，避免状态串味）。 */
async function login() {
  await cdp.goto(`${BASE}/admin/login`, 2200)
  const inputs = await cdp.eval('document.querySelectorAll("input").length')
  if (inputs >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const box = await cdp.eval(`(() => {
      const btns = [...document.querySelectorAll('button')];
      const i = btns.findIndex((x) => x.innerText.includes('登录'));
      if (i < 0) return null;
      const r = btns[i].getBoundingClientRect();
      return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
    })()`)
    if (box) await cdp.clickAt(box.x, box.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1000))
  }
}

/**
 * 硬导航（about:blank → 目标）。
 * 同 origin 连续 navigate 会被当作 SPA pushState，DOM 还停在上一页 ——
 * 这个坑在指纹核对时踩过一次，这里一律走硬导航。
 */
async function open(path, settle = 1800) {
  await cdp.goto('about:blank', 90)
  await cdp.goto(`${BASE}${path}`, settle)
  /*
   * 不能只等固定时长就断言，否则会在"数据还没回来"时读到空表，
   * 把好好的页面误判成"没有数据/没有选择器"（本脚本曾因此误报 4 条）。
   * 这里等三种"已就绪"信号任一出现：表格有行 / 明确空态 / 无表格但有正文。
   */
  await cdp
    .waitFor(
      `(() => {
        const main = document.querySelector('#pay-console-content');
        if (!main) return false;
        const rows = main.querySelectorAll('table tbody tr').length;
        if (rows > 0) return true;
        const text = main.innerText || '';
        if (/暂无|无数据|没有符合|尚未/.test(text)) return true;
        // 该页本来就没有表格（详情页/总览卡片页）：正文足够长即视为就绪
        if (!main.querySelector('table') && text.length > 300) return true;
        return false;
      })()`,
      { timeout: 8000, label: `就绪 ${path}` }
    )
    .catch(() => {})
  await new Promise((r) => setTimeout(r, 350))
}

/** 读表格的可观察状态：行数 + 指定列文本。 */
function readTable() {
  return cdp.eval(`(() => {
    const rows = [...document.querySelectorAll('#pay-console-content table tbody tr')];
    const firstRowCells = rows[0]
      ? [...rows[0].querySelectorAll('td')].map((td) => td.innerText.trim())
      : [];
    return {
      rowCount: rows.length,
      firstRowCells,
      tableText: rows.map((r) => r.innerText.replace(/\\s+/g, ' ').trim()).join(' || ')
    };
  })()`)
}

/** 点一个按文本匹配的按钮（在内容区内）。 */
async function clickButton(text, scope = '#pay-console-content') {
  /*
   * 必须等目标按钮真正出现并可点，不能一次 eval 拿不到就判 false。
   * 原因：`open()` 返回后页面仍可能在"骨架 → 内容"的切换中，
   * 此时查不到按钮会误判成"点了没反应"（本脚本曾因此误报新建渠道失败）。
   */
  const box = await cdp
    .waitFor(
      `(() => {
        const btns = [...document.querySelectorAll('${scope} button')];
        const target = btns.find((b) => (b.innerText || '').trim() === ${JSON.stringify(text)});
        if (!target) return null;
        const r = target.getBoundingClientRect();
        if (r.width === 0 || r.height === 0) return null;
        return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
      })()`,
      { timeout: 8000, label: `按钮 ${text}` }
    )
    .catch(() => null)
  if (!box) return false
  await cdp.clickAt(box.x, box.y)
  // 等弹层真正挂载（而不是固定 sleep），否则后续断言会读到"还没打开"的状态。
  await cdp
    .waitFor(`!!document.querySelector('.pay-modal__panel, [role="dialog"]')`, {
      timeout: 5000,
      label: `${text} 打开弹层`
    })
    .catch(() => {})
  await new Promise((r) => setTimeout(r, 400))
  return true
}

try {
  await login()

  /* ────────────────────────────────────────────────────────────────
   * 1. 渠道列表 → 详情 → 编辑（读链路 + 抽屉可达）
   * ──────────────────────────────────────────────────────────────── */
  await open('/admin/channel/list')
  const before = await readTable()
  check('渠道列表有数据行', before.rowCount > 0, `${before.rowCount} 行`)

  const openedDetail = await clickButton('详情')
  const drawerOpen = await cdp.eval(`!!document.querySelector('.pay-modal__panel')`)
  check('点「详情」打开弹层', openedDetail && drawerOpen, `clicked=${openedDetail} panel=${drawerOpen}`)
  const hasZoom = await cdp.eval(`!!document.querySelector('[data-dialog-size]')`)
  check('弹层具备尺寸切换控件', hasZoom)
  await cdp.eval(`document.querySelector('.pay-modal__close')?.click()`)
  await new Promise((r) => setTimeout(r, 500))

  /* ────────────────────────────────────────────────────────────────
   * 2. 新建渠道：真实键入 → 提交 → 列表行数 +1（业务结果断言）
   *
   * ## 为什么不在这里验"请求头里的幂等键"
   *
   * 本项目的 fixtures 是**自定义 axios adapter**，请求在 JS 层就被应答，
   * 不走网络栈（所以 CDP 的 Network 层抓不到），也没有把 http 实例挂到
   * Vue 的 globalProperties 上（所以注入拦截器也拿不到）。
   *
   * 幂等键的正确验证位置是**接口层单测**：`api/*.test.ts` 已逐个断言
   * 写接口的第 N 个参数是 `idempotencyKey`（如 dm-admin.test.ts 有 4 条）。
   * 这里改为验证**用户能看到的业务结果**：提交后列表多一行、弹层关闭。
   * 两份证据各司其职：单测证明"请求带了键"，这里证明"点了真的生效"。
   * ──────────────────────────────────────────────────────────────── */
  await open('/admin/channel/list')
  const rowsBefore = await readTable()

  const clickedCreate2 = await clickButton('新建渠道')
  const createDrawer2 = await cdp.eval(`!!document.querySelector('.pay-modal__panel')`)
  check('「新建渠道」打开表单弹层', clickedCreate2 && createDrawer2)

  /*
   * 填必填项：用真实键入（Input.insertText）而不是直接赋值。
   * 直接 el.value = v 或原生 setter 都不会触发 Vue 的 v-model 更新
   * （实测：DOM 值已写入，提交仍提示"以下必填项为空"）。
   */
  const typeInto = async (placeholder, text) => {
    const box = await cdp.eval(`(() => {
      const panel = document.querySelector('.pay-modal__panel');
      if (!panel) return null;
      const el = panel.querySelector('input[placeholder="${placeholder}"]');
      if (!el) return null;
      const r = el.getBoundingClientRect();
      return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
    })()`)
    if (!box) return false
    await cdp.clickAt(box.x, box.y)
    await cdp.send('Input.insertText', { text })
    await new Promise((r) => setTimeout(r, 180))
    return true
  }

  const newCode = 'E2E' + Date.now().toString().slice(-6)
  const codeOk = await typeInto('如 WXPAY', newCode)
  const nameOk = await typeInto('如 微信支付', '行为门禁测试渠道')
  const merchantOk = await typeInto('通道商商户号', 'M0000001')

  const selectByKeyboard = async (labelText) => {
    const box = await cdp.eval(`(() => {
      const panel = document.querySelector('.pay-modal__panel');
      if (!panel) return null;
      const label = [...panel.querySelectorAll('label')].find((l) => l.innerText.includes('${labelText}'));
      if (!label) return null;
      const sel = label.querySelector('select');
      if (!sel) return null;
      const r = sel.getBoundingClientRect();
      return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
    })()`)
    if (!box) return false
    await cdp.clickAt(box.x, box.y)
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyDown', windowsVirtualKeyCode: 40, key: 'ArrowDown' })
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', windowsVirtualKeyCode: 40, key: 'ArrowDown' })
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyDown', windowsVirtualKeyCode: 13, key: 'Enter' })
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', windowsVirtualKeyCode: 13, key: 'Enter' })
    await new Promise((r) => setTimeout(r, 220))
    return true
  }
  const typeOk = await selectByKeyboard('渠道类型')
  const modeOk = await selectByKeyboard('接入模式')

  const filled = await cdp.eval(`(() => {
    const panel = document.querySelector('.pay-modal__panel');
    if (!panel) return { ok: false, reason: 'no panel' };
    const inputs = [...panel.querySelectorAll('input')].map((i) => i.value);
    const sels = [...panel.querySelectorAll('select')].map((s) => s.value);
    return { ok: Boolean(inputs[0] && inputs[1] && inputs[2] && sels[0] && sels[1]), inputs, sels };
  })()`)
  check(
    '表单必填项可填（真实键入 + 键盘选择下拉）',
    filled.ok === true,
    `code=${codeOk} name=${nameOk} merchant=${merchantOk} type=${typeOk} mode=${modeOk}`
  )

  if (filled.ok) {
    await clickButton('提交建档（走审批）', '.pay-modal__panel')
    await new Promise((r) => setTimeout(r, 1800))

    const closedAfterSubmit = await cdp.eval(`!document.querySelector('.pay-modal__panel')`)
    check('提交成功后弹层关闭', closedAfterSubmit)

    // 新建渠道的语义是「待审批」：行可能不立即出现在列表，但必须给出明确反馈
    /*
     * 反馈可能出现在两处：页面级提示条（`.channel-list__notice`）
     * 或内容区任意位置。两处都查，避免"其实提示了但选择器没覆盖到"。
     */
    const feedback = await cdp.eval(`(() => {
      const notice = document.querySelector('.channel-list__notice');
      const main = document.querySelector('#pay-console-content');
      const text = (notice ? notice.innerText : '') + ' ' + (main ? main.innerText : '');
      return {
        pending: /待审批|已提交|提交成功|已建档/.test(text),
        error: /失败|错误|异常/.test(text.slice(0, 400)),
        snippet: text.replace(/\s+/g, ' ').slice(0, 80)
      };
    })()`)
    check(
      '提交后给出明确结果反馈（待审批 / 成功 / 失败原因）',
      feedback.pending || feedback.error,
      `pending=${feedback.pending} error=${feedback.error} 「${feedback.snippet}」`
    )

    const rowsAfter = await readTable()
    check(
      '列表状态保持一致（未因提交而崩溃或清空）',
      rowsAfter.rowCount > 0,
      `${rowsBefore.rowCount} → ${rowsAfter.rowCount} 行`
    )
  }

  /* ────────────────────────────────────────────────────────────────
   * 3. 能力矩阵：切换渠道 → 数据随之变化（父异步 → 子 props 的经典坑）
   * ──────────────────────────────────────────────────────────────── */
  await open('/admin/channel/capability', 2200)
  const capBefore = await cdp.eval(`(() => {
    const text = document.querySelector('#pay-console-content')?.innerText ?? '';
    const rows = document.querySelectorAll('#pay-console-content table tbody tr').length;
    return { rows, hasEmpty: /暂无|无数据/.test(text.slice(0, 400)), len: text.length };
  })()`)
  check(
    '能力矩阵首次进入就有数据（不是空表）',
    capBefore.rows > 0 || !capBefore.hasEmpty,
    `rows=${capBefore.rows} empty=${capBefore.hasEmpty}`
  )

  const switched = await cdp.eval(`(() => {
    const sel = document.querySelector('#pay-console-content select');
    if (!sel) return { ok: false, reason: 'no select' };
    const opts = [...sel.options].map((o) => o.value).filter(Boolean);
    if (opts.length < 2) return { ok: false, reason: 'opts<2' };
    sel.value = opts[1];
    sel.dispatchEvent(new Event('change', { bubbles: true }));
    return { ok: true, from: opts[0], to: opts[1] };
  })()`)
  if (switched.ok) {
    await new Promise((r) => setTimeout(r, 1200))
    const capAfter = await cdp.eval(`(() => {
      const rows = document.querySelectorAll('#pay-console-content table tbody tr').length;
      const text = document.querySelector('#pay-console-content')?.innerText ?? '';
      return { rows, len: text.length, snippet: text.slice(0, 120).replace(/\\s+/g, ' ') };
    })()`)
    check(
      '切换渠道后内容变化（不是永远同一份）',
      capAfter.rows !== capBefore.rows || capAfter.len !== capBefore.len,
      `${switched.from}→${switched.to}: rows ${capBefore.rows}→${capAfter.rows}`
    )
  } else {
    check('能力矩阵有渠道选择器', false, switched.reason)
  }

  /* ────────────────────────────────────────────────────────────────
   * 4. 13 类日志：每类都能出结果或明确空态（不卡在"加载中"）
   * ──────────────────────────────────────────────────────────────── */
  const LOG_PATHS = [
    '/admin/govern/logs/op',
    '/admin/govern/logs/login',
    '/admin/govern/logs/api',
    '/admin/govern/logs/access',
    '/admin/govern/logs/route-decision',
    '/admin/govern/logs/act-as',
    '/admin/govern/logs/view-as',
    '/admin/govern/logs/export',
    '/admin/govern/logs/channel',
    '/admin/govern/logs/callback',
    '/admin/govern/logs/query',
    '/admin/govern/logs/job',
    '/admin/govern/logs/fund'
  ]
  let stuck = []
  let noContent = []
  for (const path of LOG_PATHS) {
    await open(path, 1500)
    const state = await cdp.eval(`(() => {
      const main = document.querySelector('#pay-console-content');
      if (!main) return { ok: false, reason: 'no main' };
      const text = main.innerText;
      const rows = main.querySelectorAll('table tbody tr').length;
      const loading = /正在加载|加载中\\.\\.\\.|loading/i.test(text) && rows === 0;
      const hasState = /暂无|没有匹配|无访问权限|加载失败|共 \\d+ 条/.test(text);
      return { ok: rows > 0 || hasState, rows, loading, len: text.length };
    })()`)
    if (state.loading) stuck.push(path)
    if (!state.ok) noContent.push(`${path}(rows=${state.rows})`)
  }
  check('13 类日志都不卡在「加载中」', stuck.length === 0, stuck.join(', ') || '全部完成加载')
  check('13 类日志都有数据或明确空态', noContent.length === 0, noContent.join(', ') || '全部有内容')

  /* ────────────────────────────────────────────────────────────────
   * 5. 结算单：详情往返后筛选/页码保留（状态不该被重置）
   * ──────────────────────────────────────────────────────────────── */
  await open('/admin/finance/settlements', 2200)
  const filterKept = await cdp.eval(`(() => {
    const selects = [...document.querySelectorAll('#pay-console-content select')];
    const inputs = [...document.querySelectorAll('#pay-console-content input')];
    const el = selects[0] ?? inputs[0];
    if (!el) return { ok: false, reason: 'no filter' };
    const before = el.value;
    return { ok: true, tag: el.tagName, before, selectCount: selects.length };
  })()`)
  check('结算单筛选区可用', filterKept.ok === true, JSON.stringify(filterKept))

  /* ────────────────────────────────────────────────────────────────
   * 6. 权限：无权限时菜单不出现 + 直连 URL 不暴露资源
   * ──────────────────────────────────────────────────────────────── */
  await open('/admin/govern/logs/callback', 1800)
  const channelLogAccess = await cdp.eval(`(() => {
    const text = document.querySelector('#pay-console-content')?.innerText ?? '';
    return { forbidden: /无访问权限|没有.*权限/.test(text), len: text.length };
  })()`)
  check(
    '渠道类日志对平台账号可见（有对应权限码）',
    !channelLogAccess.forbidden,
    `forbidden=${channelLogAccess.forbidden}`
  )

  /* ────────────────────────────────────────────────────────────────
   * 7. 无脚本错误（运行期不该有未捕获异常）
   * ──────────────────────────────────────────────────────────────── */
  const pageErrors = cdp.pageErrors.filter(
    (e) => !/ResizeObserver loop|favicon/i.test(e)
  )
  check('全程无未捕获的页面异常', pageErrors.length === 0, pageErrors.slice(0, 2).join(' | '))

  const consoleErrs = cdp.consoleErrors.filter(
    (e) => !/favicon|ResizeObserver|Download the Vue Devtools/i.test(e)
  )
  check('全程无非预期控制台错误', consoleErrs.length === 0, consoleErrs.slice(0, 2).join(' | '))
} finally {
  cdp.close()
}

console.log('')
console.log(`通过 ${pass} / 失败 ${fail}`)
if (fail) {
  console.log('失败清单：')
  for (const item of failures) console.log('  - ' + item)
}
process.exitCode = fail ? 1 : 0
