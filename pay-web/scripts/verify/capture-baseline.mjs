#!/usr/bin/env node
/**
 * 重构前基线采集：登录 → 控制台 → 关键页面，截图 + 记录 DOM 结构指纹。
 *
 * 指纹用于重构后对比"业务行为是否一致"：菜单项文本集合、表格表头、筛选字段、
 * 每页主操作按钮文案。这些是"功能"而非"样式"，变了就是业务行为变了。
 */
import { writeFileSync, mkdirSync } from 'node:fs'
import { Cdp, Checks } from './cdp.mjs'

const OUT = 'docs/refactor-v7'
const SHOTS = `${OUT}/shots`
mkdirSync(SHOTS, { recursive: true })

const PAGES = [
  { key: 'workbench', path: '/admin/', name: '工作台' },
  { key: 'channels', path: '/admin/channel/channels', name: '渠道列表' },
  { key: 'sources', path: '/admin/channel/sources', name: '号源列表' },
  { key: 'sp', path: '/admin/sp', name: '服务商管理' },
  { key: 'mch', path: '/admin/mch', name: '商户管理' },
  { key: 'dm', path: '/admin/dm', name: '直连商户' },
  { key: 'orders', path: '/admin/trade/orders', name: '交易流水' },
  { key: 'settlements', path: '/admin/finance/settlements', name: '结算单' },
  { key: 'recon', path: '/admin/finance/recon', name: '对账与差异' },
  { key: 'route', path: '/admin/route/rules', name: '路由规则' },
  { key: 'risk', path: '/admin/risk/rules', name: '风控规则' },
  { key: 'open', path: '/admin/open/apps', name: '开放应用' },
  { key: 'plans', path: '/admin/saas/plans', name: '套餐档位' },
  { key: 'tenants', path: '/admin/saas/tenants', name: '租户生命周期' },
  { key: 'govern', path: '/admin/govern', name: '平台治理' },
  { key: 'logs', path: '/admin/govern/logs', name: '日志中心' }
]

const cdp = await Cdp.connect()
const checks = new Checks()
const snapshot = { capturedAt: new Date().toISOString(), pages: {}, menu: null, nav: null }

/** 采集一页的"功能指纹"：标题、表头、筛选项、主按钮、页签。 */
const FINGERPRINT = `(() => {
  const txt = (el) => (el ? el.innerText.trim().replace(/\\s+/g, ' ') : '');
  const uniq = (arr) => [...new Set(arr.filter(Boolean))];
  return {
    h1: uniq([...document.querySelectorAll('h1')].map(txt)),
    tableHeaders: uniq([...document.querySelectorAll('table thead th')].map(txt)),
    tableRowCount: document.querySelectorAll('table tbody tr').length,
    tabs: uniq([...document.querySelectorAll('[data-tab], [role=tab]')].map(txt)),
    inputs: uniq([...document.querySelectorAll('form input, form select, .pay-query-form input, .pay-query-form select')].map(el => el.placeholder || el.name || el.type)),
    buttons: uniq([...document.querySelectorAll('button, a.button')].map(txt).filter(t => t && t.length < 16)),
    hasTable: !!document.querySelector('table'),
    bodyLen: document.body.innerText.length
  };
})()`

try {
  // 登录
  await cdp.goto('http://127.0.0.1:5173/admin/login', 2000)
  const inputs = await cdp.eval('[...document.querySelectorAll("input")].length')
  await cdp.typeInto('input', 'PLATFORM', { index: 0 })
  await cdp.typeInto('input', 'admin', { index: 1 })
  await cdp.typeInto('input', 'Mili@2026', { index: 2 })
  // TOTP 可选：留空
  await cdp.clickAt(0, 0)
  await cdp.clickSelector('button', { index: 0 })
  await cdp.waitFor('location.pathname.startsWith("/admin") && !location.pathname.includes("login")', {
    timeout: 12000,
    label: '登录后进入控制台'
  })
  checks.ok('登录成功进入控制台', await cdp.eval('location.pathname'))

  // 菜单结构指纹（重构前后必须都能到达所有页面）
  await new Promise((r) => setTimeout(r, 1200))
  const menu = await cdp.eval(`(() => {
    const txt = (el) => (el ? el.innerText.trim().replace(/\\s+/g, ' ') : '');
    const sections = [...document.querySelectorAll('.pay-console__section')].map(sec => ({
      title: txt(sec.querySelector('.pay-console__section-title, .pay-console__link')),
      items: [...sec.querySelectorAll('a.pay-console__link, .pay-console__item-lead, .pay-console__group-head')].map(txt)
    }));
    return { sections, links: [...document.querySelectorAll('.pay-console__menu a')].map(a => ({ text: txt(a), href: a.getAttribute('href') })) };
  })()`)
  snapshot.menu = menu
  checks.check('侧栏渲染出菜单分组', menu.sections.length > 0, `${menu.sections.length} 组`)
  checks.check('侧栏有可点击叶子入口', menu.links.length > 5, `${menu.links.length} 个`)

  // 逐页采集
  for (const page of PAGES) {
    await cdp.goto(`http://127.0.0.1:5173${page.path}`, 1600)
    try {
      await cdp.waitFor('document.body.innerText.length > 60', { timeout: 8000, label: page.name })
    } catch {
      /* 继续采集，记录失败 */
    }
    const fp = await cdp.eval(FINGERPRINT)
    snapshot.pages[page.key] = { ...page, fingerprint: fp }
    await cdp.screenshot(`${SHOTS}/before-${page.key}.png`)
    checks.check(`页面可打开：${page.name}`, fp.bodyLen > 60, `正文 ${fp.bodyLen} 字 / 表头 ${fp.tableHeaders.length}`)
  }

  snapshot.consoleErrors = cdp.consoleErrors
  snapshot.pageErrors = cdp.pageErrors
  writeFileSync(`${OUT}/baseline-ui.json`, `${JSON.stringify(snapshot, null, 2)}\n`)
  writeFileSync(
    `${OUT}/baseline-report.json`,
    `${JSON.stringify(checks.report('重构前基线采集', { consoleErrors: cdp.consoleErrors, pageErrors: cdp.pageErrors }), null, 2)}\n`
  )

  console.log(`通过 ${checks.passCount} / 失败 ${checks.failCount}`)
  for (const i of checks.items.filter((x) => !x.pass)) console.log(`FAIL ${i.name} — ${i.detail}`)
  console.log(`菜单分组 ${snapshot.menu.sections.length}，叶子链接 ${snapshot.menu.links.length}`)
  if (cdp.consoleErrors.length) console.log('console errors:', cdp.consoleErrors.slice(0, 5))
  if (cdp.pageErrors.length) console.log('page errors:', cdp.pageErrors.slice(0, 5))
} finally {
  cdp.close()
}
