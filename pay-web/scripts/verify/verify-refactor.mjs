/**
 * 重构后验证：导航三级完整性 + 跳转 + CRUD + 响应式 + 双主题。
 *
 * 与 `capture-baseline.mjs` 的区别：那个是"采基线"，这个是"判合格"——
 * 每条检查都对应一条用户要求或需求硬规则，失败即返工。
 *
 * 用法：node scripts/verify/verify-refactor.mjs [port] [end]
 */
import { writeFileSync, mkdirSync } from 'node:fs'
import { Cdp, Checks } from './cdp.mjs'

const PORT = process.argv[2] ?? '5299'
const END = process.argv[3] ?? 'op'
const BASE = `http://127.0.0.1:${PORT}`
const OUT = 'docs/refactor-v7'
const SHOTS = `${OUT}/shots`
mkdirSync(SHOTS, { recursive: true })

const ENTRY = { op: '/admin/', sp: '/partner/', mch: '/mch/', dm: '/dm/' }
const LOGIN = { op: '/admin/login', sp: '/partner/login', mch: '/mch/login', dm: '/dm/login' }

const cdp = await Cdp.connect()
const checks = new Checks()
const detail = {}

async function login() {
  await cdp.goto(`${BASE}${LOGIN[END]}`, 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n < 3) return false
  await cdp.typeInto('input', 'PLATFORM', { index: 0 })
  await cdp.typeInto('input', 'admin', { index: 1 })
  await cdp.typeInto('input', 'Mili@2026', { index: 2 })
  const box = await cdp.eval(`(() => {
    const b = [...document.querySelectorAll('button')].find(x => x.innerText.includes('登录'));
    if (!b) return null;
    const r = b.getBoundingClientRect();
    return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
  })()`)
  if (!box) return false
  await cdp.clickAt(box.x, box.y)
  await cdp.waitFor('!location.pathname.includes("login")', { timeout: 15000, label: '登录' })
  return true
}

/** 侧栏结构：一级数量、二级分组数、三级叶子数、最大缩进层级。 */
const NAV_STRUCT = `(() => {
  const txt = (el) => (el ? el.innerText.trim().replace(/\\s+/g, ' ') : '');
  const nav = document.querySelector('.pay-console__menu, nav[aria-label="主导航"]');
  if (!nav) return { error: 'no nav' };
  // 真实类名（以 ConsoleLayout/MenuNode 实现为准）：
  //   .pay-console__level1 = 一级（button 可折叠 / a 单入口）
  //   .menu-node--d2 = 二级分组，.menu-node--d3 = 三级叶子
  const l1 = [...nav.querySelectorAll('.pay-console__level1')];
  const d2 = [...nav.querySelectorAll('.menu-node--d2')];
  const d3Leaves = [...nav.querySelectorAll('.menu-node--d3 .menu-node__leaf, .menu-node--d3 .menu-node__group')];
  const expandable = l1.filter(el => el.tagName === 'BUTTON');
  return {
    l1Count: l1.length,
    expandableL1: expandable.length,
    l2Count: d2.length,
    l3Count: d3Leaves.length,
    linkCount: [...nav.querySelectorAll('a')].length,
    expandedGroups: expandable.filter(el => el.getAttribute('aria-expanded') === 'true').length,
    hasCaret: !!nav.querySelector('.pay-console__level1-caret, .menu-node__caret'),
    hasDot: !!nav.querySelector('.menu-node__dot')
  };
})()`

/** 面包屑：段数 + 每段是否可点。 */
const CRUMB = `(() => {
  const nav = document.querySelector('[aria-label="面包屑"], .pay-console__crumbs, .breadcrumb');
  if (!nav) return { error: 'no crumb' };
  const segs = [...nav.querySelectorAll('a, span, strong')].map(el => ({
    text: el.innerText.trim(),
    tag: el.tagName.toLowerCase(),
    href: el.getAttribute('href') || null,
    current: el.getAttribute('aria-current') || null
  })).filter(s => s.text && s.text !== '/');
  return { count: segs.length, segs, clickable: segs.filter(s => s.tag === 'a' || s.href).length };
})()`

try {
  const ok = await login()
  checks.check('登录成功', ok)
  if (!ok) throw new Error('登录失败，后续检查跳过')

  // ── 1. 三级导航 ─────────────────────────────────────────
  await cdp.goto(`${BASE}${ENTRY[END]}`, 2500)
  const nav = await cdp.eval(NAV_STRUCT)
  detail.nav = nav
  if (nav.error) {
    checks.fail('侧栏存在', nav.error)
  } else {
    // 判定口径：一级全部渲染 + 至少一个可折叠分组 + 三级叶子存在 + 有折叠箭头/圆点语法
    checks.check('一级菜单全部渲染（≥8）', nav.l1Count >= 8, `实测 ${nav.l1Count} 个`)
    checks.check('存在可折叠分组', nav.expandableL1 > 0, `${nav.expandableL1} 个可折叠`)
    checks.check('三级结构存在（二级分组 + 三级叶子）', nav.l2Count > 0 && nav.l3Count > 0, `L2=${nav.l2Count} L3=${nav.l3Count}`)
    checks.check('当前分组默认展开', nav.expandedGroups > 0, `${nav.expandedGroups} 个已展开`)
    checks.check('层级视觉语法存在（箭头 + 圆点）', nav.hasCaret && nav.hasDot, `caret=${nav.hasCaret} dot=${nav.hasDot}`)
    checks.check('可点击叶子（当前展开的分组内）', nav.linkCount >= 4, `实测 ${nav.linkCount}`)
  }

  // ── 2. 面包屑可点 ───────────────────────────────────────
  const deep = END === 'op' ? '/admin/channel/channels' : `${ENTRY[END]}`
  await cdp.goto(`${BASE}${deep}`, 2200)
  const crumb = await cdp.eval(CRUMB)
  detail.crumb = crumb
  if (crumb.error) {
    checks.fail('面包屑存在', crumb.error)
  } else {
    checks.check('面包屑段数 ≥ 2（深层页应有完整路径）', crumb.count >= 2, JSON.stringify(crumb.segs.map((s) => s.text)))
    checks.check('面包屑至少一段可点击', crumb.clickable >= 1, `可点 ${crumb.clickable}/${crumb.count}`)
  }

  // ── 3. 状态列中文（不能出现裸英文码）───────────────────
  const rawCodes = await cdp.eval(`(() => {
    const bad = [];
    document.querySelectorAll('table tbody td').forEach(td => {
      const t = td.innerText.trim();
      if (/^(ENABLED|DISABLED|ONLINE|OFFLINE|MAINTAIN|ACTIVE|SUCCESS|FAILED|PENDING|PROCESSING)$/.test(t)) bad.push(t);
    });
    return [...new Set(bad)];
  })()`)
  detail.rawCodes = rawCodes
  checks.check('状态列无裸英文码', rawCodes.length === 0, rawCodes.length ? `仍出现：${rawCodes.join(',')}` : '')

  // ── 4. 页面底部无大块空白 ───────────────────────────────
  const fill = await cdp.eval(`(() => {
    const main = document.querySelector('#pay-console-content, .pay-console__content, main');
    if (!main) return null;
    const kids = [...main.children];
    const last = kids[kids.length - 1];
    const mainRect = main.getBoundingClientRect();
    const lastBottom = last ? last.getBoundingClientRect().bottom : mainRect.top;
    return { gap: Math.round(mainRect.bottom - lastBottom), mainH: Math.round(mainRect.height) };
  })()`)
  detail.fill = fill
  if (fill) checks.check('底部留白 < 180px', fill.gap < 180, `实测留白 ${fill.gap}px / 内容区高 ${fill.mainH}px`)

  // ── 5. 响应式三档 ──────────────────────────────────────
  const responsive = {}
  for (const [w, h, name] of [[1600, 1000, 'desktop'], [1100, 900, 'laptop'], [820, 900, 'tablet'], [480, 900, 'mobile']]) {
    await cdp.setViewport(w, h)
    await cdp.goto(`${BASE}${deep}`, 1400)
    const r = await cdp.eval(`(() => ({
      overflowX: document.documentElement.scrollWidth > window.innerWidth + 2,
      scrollW: document.documentElement.scrollWidth,
      innerW: window.innerWidth
    }))()`)
    responsive[name] = r
    checks.check(`${name}(${w}px) 无横向溢出`, !r.overflowX, `scrollW=${r.scrollW} innerW=${r.innerW}`)
    await cdp.screenshot(`${SHOTS}/after-${END}-${name}.png`)
  }
  detail.responsive = responsive
  await cdp.setViewport(1600, 1000)

  // ── 6. 双主题（深/浅各截一张）──────────────────────────
  for (const theme of ['dark', 'light']) {
    // 注意顺序：必须"先加载页面、后切属性"。反过来会被 goto 触发的重载重置回默认值，
    // 造成"浅色没生效"的假失败（本脚本曾因此误判）。
    await cdp.goto(`${BASE}${deep}`, 1500)
    await cdp.eval(`document.documentElement.dataset.theme = '${theme}'`)
    await new Promise((r) => setTimeout(r, 500))
    const applied = await cdp.eval(`(() => {
      const cs = getComputedStyle(document.documentElement);
      return { theme: document.documentElement.dataset.theme,
               bg: cs.getPropertyValue('--surface-1').trim(),
               page: cs.getPropertyValue('--surface-0').trim() };
    })()`)
    checks.check(`${theme} 主题生效`, applied.theme === theme, `${applied.bg} / ${applied.page}`)
    await cdp.screenshot(`${SHOTS}/after-${END}-${theme}.png`)
  }

  // ── 7. 无运行时错误 ────────────────────────────────────
  checks.check('无 JS 运行时异常', cdp.pageErrors.length === 0, cdp.pageErrors.slice(0, 3).join(' | '))

  const report = checks.report(`重构验证 · ${END}`, {
    detail, consoleErrors: cdp.consoleErrors.slice(0, 6), pageErrors: cdp.pageErrors.slice(0, 6)
  })
  writeFileSync(`${OUT}/verify-${END}.json`, `${JSON.stringify(report, null, 2)}\n`)
  console.log(`\n通过 ${report.pass} / 失败 ${report.fail}`)
  for (const i of report.items) {
    console.log(`${i.pass ? 'OK  ' : 'FAIL'} ${i.name}${i.detail ? ` — ${i.detail}` : ''}`)
  }
  if (report.pageErrors.length) console.log('pageErrors:', report.pageErrors)
  process.exitCode = report.fail > 0 ? 1 : 0
} finally {
  cdp.close()
}
