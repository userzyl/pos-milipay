#!/usr/bin/env node
/**
 * CDP 客户端自检：确认"真实点击"能力可用，并采集重构前四端基线快照。
 *
 * 这一步只读，不改任何文件；产出：
 *   docs/refactor-v7/shots/before-<end>-*.png
 *   docs/refactor-v7/baseline-ui.json
 */
import { writeFileSync, mkdirSync } from 'node:fs'
import { Cdp, Checks } from './cdp.mjs'

const OUT = 'docs/refactor-v7'
mkdirSync(`${OUT}/shots`, { recursive: true })

const ACCOUNTS = {
  op: { base: '/admin/', user: process.env.OP_USER ?? 'admin_op', pass: process.env.DEMO_PASS ?? 'Mili@2026' }
}

const cdp = await Cdp.connect()
const checks = new Checks()

try {
  await cdp.goto('http://127.0.0.1:5173/admin/login', 2500)
  const loginText = await cdp.eval('document.body.innerText.slice(0, 600)')
  checks.check('登录页可渲染', loginText.length > 20, loginText.slice(0, 120).replace(/\n/g, ' | '))

  // 找出页面里所有可输入框与按钮，作为"真点击"能力的证据
  const fields = await cdp.eval(`(() => {
    const inputs = [...document.querySelectorAll('input')].map(i => ({
      type: i.type, name: i.name, placeholder: i.placeholder, id: i.id
    }));
    const buttons = [...document.querySelectorAll('button')].map(b => b.innerText.trim()).filter(Boolean);
    return { inputs, buttons };
  })()`)
  checks.check('登录表单存在输入框', fields.inputs.length > 0, JSON.stringify(fields.inputs))
  checks.check('登录表单存在按钮', fields.buttons.length > 0, JSON.stringify(fields.buttons))

  await cdp.screenshot(`${OUT}/shots/before-op-login.png`)

  // 验证真实点击：点第一个输入框，检查焦点确实落上去
  if (fields.inputs.length > 0) {
    await cdp.clickSelector('input')
    const focused = await cdp.eval('document.activeElement && document.activeElement.tagName')
    checks.check('真实坐标点击使输入框获得焦点', focused === 'INPUT', String(focused))
    await cdp.typeInto('input', 'test-value')
    const typed = await cdp.eval('document.querySelector("input").value')
    checks.check('真实键入写入 v-model', String(typed).includes('test'), String(typed))
  }

  const report = checks.report('CDP 自检与登录页基线', {
    url: await cdp.eval('location.href'),
    consoleErrors: cdp.consoleErrors,
    pageErrors: cdp.pageErrors
  })
  writeFileSync(`${OUT}/cdp-smoke-report.json`, `${JSON.stringify(report, null, 2)}\n`)
  console.log(`通过 ${report.pass} / 失败 ${report.fail}`)
  for (const item of report.items) {
    console.log(`${item.pass ? 'OK  ' : 'FAIL'} ${item.name}${item.detail ? ` — ${item.detail}` : ''}`)
  }
  if (report.consoleErrors.length) console.log('console errors:', report.consoleErrors)
  if (report.pageErrors.length) console.log('page errors:', report.pageErrors)
} finally {
  cdp.close()
}
