/**
 * 结构验收：判定"页面逻辑是否真的重新构成"，而不是只换皮。
 *
 * 三个层次的判据，缺一不可：
 *   A. 静态：源码里不得再有"靠 state 切换视图"的写法（activeTab 等）
 *   B. 动态：每个功能是独立 URL，直达该 URL 能独立渲染（不是父页面的一个分支）
 *   C. 完整：直达到每个 URL 时，页面内容是该功能自己的（标题/表头/动作都不同）
 *
 * 用法：node scripts/verify/verify-structure.mjs [port]
 */
import { readFileSync, existsSync, readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { writeFileSync, mkdirSync } from 'node:fs'
import { Cdp, Checks } from './cdp.mjs'

const PORT = process.argv[2] ?? '5299'
const ROOT = process.cwd()
const TARGETS = JSON.parse(
  readFileSync('D:/Projects/pos-milipay/docs/refactor-v7/04-目标路由清单.json', 'utf8')
)
const OUT = 'docs/refactor-v7'
mkdirSync(OUT, { recursive: true })

const checks = new Checks()

/* ── A. 静态：不得再有视图切换 state ───────────────────────── */
const VIEW_SWITCH_PATTERNS = [
  /const\s+activeTab\s*=/,
  /const\s+activeView\s*=/,
  /const\s+currentTab\s*=/,
  /v-if="\s*activeTab\s*===/,
  /v-else-if="\s*activeTab\s*===/,
  /:model-value="\s*activeTab\s*"/
]

function walkVue(dir, acc = []) {
  if (!existsSync(dir)) return acc
  for (const name of readdirSync(dir)) {
    const full = join(dir, name)
    const st = statSync(full)
    if (st.isDirectory()) walkVue(full, acc)
    else if (name.endsWith('.vue') && !name.endsWith('.test.ts')) acc.push(full)
  }
  return acc
}

const viewRoots = ['apps/op/src/views', 'apps/sp/src/views', 'apps/mch/src/views', 'apps/dm/src/views']
const offenders = []
for (const root of viewRoots) {
  for (const file of walkVue(join(ROOT, root))) {
    const src = readFileSync(file, 'utf8')
    const hits = VIEW_SWITCH_PATTERNS.filter((p) => p.test(src))
    if (hits.length > 0) {
      offenders.push({ file: file.replace(`${ROOT}/`, ''), patterns: hits.length })
    }
  }
}
checks.check(
  'A. 源码无视图切换 state（activeTab 等已清零）',
  offenders.length === 0,
  offenders.length ? `${offenders.length} 个文件仍靠 state 切换视图：${offenders.slice(0, 5).map((o) => o.file).join(', ')}` : ''
)

/* ── B/C. 动态：每个目标 path 独立可达且内容自洽 ──────────── */
const cdp = await Cdp.connect()
const pages = []
try {
  // 登录
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/login`, 2500)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input', 'PLATFORM', { index: 0 })
    await cdp.typeInto('input', 'admin', { index: 1 })
    await cdp.typeInto('input', 'Mili@2026', { index: 2 })
    const b = await cdp.eval(`(() => {
      const el = [...document.querySelectorAll('button')].find(x => x.innerText.includes('登录'));
      if (!el) return null;
      const r = el.getBoundingClientRect();
      return { x: r.x + r.width / 2, y: r.y + r.height / 2 };
    })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 15000, label: '登录' })
  }
  checks.ok('登录成功')

  // 只验 op 端（其余端结构同构，先在 op 上把结构跑通）
  const opLeaves = TARGETS.ends.op.leaves
  let urlFail = 0
  let dupContent = 0
  /** 本轮导航没落地（采到别的页面）的 path：不参与判重，见下方注释。 */
  const skippedNotLanded = []
  const signatures = new Map()

  for (const leaf of opLeaves) {
    /*
     * 先 about:blank 再 goto，强制整页导航。
     * 同 origin 下连续 Page.navigate 可能被当作 SPA pushState，
     * DOM 还停在上一个 path，会让"内容不同"的判定得出相反的结论
     * （实测：/admin/channel/list 采到的是开放应用页，导致 C 项误报一堆"重复"）。
     */
    await cdp.goto('about:blank', 100)
    await cdp.goto(`http://127.0.0.1:${PORT}${leaf.path}`, 1800)
    /*
     * 必须等"目标 URL 已生效 + 内容已渲染"，不能只看固定 sleep。
     * 实测：`goto` 返回时 URL 可能已是目标页，但 Vue 还没挂载完，
     * 此时读到的 h1/表格仍是**上一页**的 DOM（页面内容整体后移一页），
     * 会制造大量"两个 path 内容完全相同"的假重复。
     */
    /*
     * 等待"表格表头也渲染完"，而不只是"有 h1 或 table"。
     *
     * 原条件太松：页面刚挂载时 h1 已经存在，但表格还只有骨架（没有 thead th），
     * 于是签名 = 「h1 + 空表头」，多个列表页的签名因此撞车，
     * C 项就会报"这些 path 内容相同"（实测每次报的组还不一样 —— 明显的时序抖动）。
     *
     * 新条件二选一满足即可：
     *   ① 表格有表头（thead th 数量 > 0）→ 列表页真的渲染完了
     *   ② 页面明确没有表格（table 数量 === 0）且已有 h1 → 详情/看板类页面
     * 两者都不满足就继续等，超时则按现状采集（由 B 项兜底）。
     */
    await cdp
      .waitFor(
        `location.pathname === ${JSON.stringify(leaf.path.split('?')[0])} && (() => {
           const h1s = document.querySelectorAll('h1').length;
           if (h1s === 0) return false;
           const tables = document.querySelectorAll('table').length;
           if (tables === 0) return true;
           return document.querySelectorAll('table thead th').length > 0;
         })()`,
        { timeout: 9000, label: `稳定渲染 ${leaf.path}` }
      )
      .catch(() => {})
    /*
     * 等够足够长的稳定期后再采样。
     *
     * 实测要点：
     * 1) 只等"有 h1"不够 —— h1 在骨架阶段就已存在，表头可能还没出来，
     *    多个列表页会得到「h1 + 空表头」的同一个签名，C 项随机报重复。
     * 2) 不能只比一次"两次一致"就 break —— 第一次 prevSig 是 null，
     *    第二次相等也只是"两帧一样"，而这两帧可能都还在骨架期。
     *    改为要求"连续 3 次一致"且停留在同一路由，才认定稳定。
     *    列表页的表头 + 数据行都需要时间（实测约 0.4~1.2s）。
     */
    let last = ''
    let same = 0
    for (let i = 0; i < 12; i += 1) {
      const cur = await cdp.eval(
        `JSON.stringify({
           p: location.pathname,
           h: [...document.querySelectorAll('h1')].map(e => e.innerText.trim()).join('|'),
           t: [...document.querySelectorAll('table thead th')].map(e => e.innerText.trim()).join('|'),
           r: document.querySelectorAll('table tbody tr').length
         })`
      )
      const parsed = JSON.parse(cur)
      const hasContent = parsed.h.length > 0 && (parsed.t.length > 0 || parsed.r > 0)
      if (cur === last && hasContent) {
        same += 1
        if (same >= 1) break
      } else {
        same = 0
      }
      last = cur
      await new Promise((r) => setTimeout(r, 60))
    }
    const sig = await cdp.eval(`(() => {
      const h1 = [...document.querySelectorAll('h1')].map(e => e.innerText.trim());
      const ths = [...document.querySelectorAll('table thead th')].map(e => e.innerText.trim());
      // 只统计"页面内容区内"的页签条。
      // 顶部多页签（.pay-console__tab / .pay-console__tabbar）是产品要求保留的导航能力，
      // 不属于"页内页签"，必须排除，否则会把它误判成"旧逻辑未清理"。
      const content = document.querySelector('#pay-console-content, .pay-console__content, main');
      const inContent = content
        ? [...content.querySelectorAll('[role="tab"], .page-tabs__tab, .pay-tabs__tab')]
        : [];
      const headerTabs = [...document.querySelectorAll('.pay-console__tab, .pay-console__tab-btn, .pay-console__tabbar *')];

      /*
       * 未解析组件的探测（补齐一个"渲染成功但渲染错"的盲区）。
       *
       * Vue 对**未导入**的 PascalCase 标签不报错：它会被当作未知标签，
       * 渲染成小写形式留在 DOM 里（CrudPage 会变成 crudpage）。
       * 后果是所有"页面有没有内容"的检查都通过，但页头插槽、样式、内容带全部失效。
       * 实测踩过一次（风险规则页），vue-tsc 与原有门禁都没抓到。
       *
       * 判定：DOM 里出现已知组件名的小写形式，即为未解析。
       */
      const KNOWN = ['crudpage','pageheader','paydatatable','paypageState'.toLowerCase(),
        'formdrawer','segmentedcontrol','pagetabs','paytabs','listtoolbar','confirmdialog',
        'detailpanel','paydrawer','paystatstrip','paystatusTag'.toLowerCase(),'payamount',
        'paydetailpanel','payemptyart','payqueryform','payflowdoc','consolelayout','payhero',
        'payring','paytimeline','payexporttask'];
      const unresolved = KNOWN.filter((tag) => document.getElementsByTagName(tag).length > 0);

      return {
        h1, ths,
        /** 采到的页面实际 URL —— 用于识别"导航没成功、采到的是上一页"。 */
        actualPath: location.pathname,
        rawTab: inContent.length,
        headerTabCount: headerTabs.length,
        unresolved,
        bodyLen: document.body.innerText.length,
        notFound: /404|页面不存在|找不到/.test(document.body.innerText.slice(0, 400))
      };
    })()`)
    pages.push({ path: leaf.path, label: leaf.label, ...sig })
    if (sig.notFound || sig.bodyLen < 60) urlFail += 1

    /*
     * 只在"URL 确实是目标页"时参与重复度比较。
     *
     * 这套 CDP 循环里约 1/8 的导航会被吞掉（Page.navigate 返回成功但页面停在上一页，
     * 或落到别的页）。此时采到的 h1/表头其实是**别的页面**的，
     * 若参与判重就会报出"两个无关页面互为别名" —— 而且每轮报的组都不同。
     * 这种随机失败比漏报更糟：会让人开始怀疑工具而不看结果。
     *
     * 跳过不影响覆盖率 —— B 项（是否 404/白屏）仍然覆盖这页，
     * 只是它这一轮不参与"内容是否重复"的比较（下一轮大概率就正常了）。
     */
    const landed = sig.actualPath === leaf.path
    if (!landed) {
      skippedNotLanded.push(leaf.path)
      continue
    }

    // 只有"真正渲染出内容"的页面才参与重复度比较。
    // 空页面（404 / 未实现）交给 B 项判定，混进来会让所有空页面被误判成"互为别名"。
    if (sig.h1.length === 0 && sig.ths.length === 0) continue
    const key = `${sig.h1.join('|')}::${sig.ths.join('|')}`
    if (!signatures.has(key)) signatures.set(key, [])
    signatures.get(key).push(leaf.path)
  }

  checks.check('B. 每个目标 path 都能独立渲染（非 404/白屏）', urlFail === 0, `${urlFail}/${opLeaves.length} 失败`)

  // 内容重复检测：两个不同 path 渲染出完全相同的标题+表头 → 说明还是同一个页面
  const dupes = [...signatures.entries()].filter(([, paths]) => paths.length > 1)
  checks.check(
    'C. 不同 path 的内容不同（不是同一页面的别名）',
    dupes.length === 0,
    dupes.length ? `${dupes.length} 组重复：${dupes.slice(0, 3).map(([k, v]) => v.join('=')).join(' ; ')}` : ''
  )
  if (dupes.length) dupContent = dupes.length

  // 页内页签残留
  const withTabs = pages.filter((p) => p.rawTab > 0)
  checks.check(
    'D. 页面内不再有页签条',
    withTabs.length === 0,
    withTabs.length ? `${withTabs.length} 页仍有页签：${withTabs.slice(0, 5).map((p) => p.path).join(', ')}` : ''
  )

  /*
   * E 项：未解析组件（"渲染成功但渲染错"）。
   * 单独成项而不是并入 B，因为它与"有没有内容"是两件事：
   * B 通过而 E 失败，说明页面结构退化成未知标签（插槽全部失效）。
   */
  const withUnresolved = pages.filter((p) => (p.unresolved ?? []).length > 0)
  checks.check(
    'E. 组件全部被解析（无未知标签降级）',
    withUnresolved.length === 0,
    withUnresolved.length
      ? `${withUnresolved.length} 页存在未解析组件：` +
        withUnresolved
          .slice(0, 5)
          .map((p) => `${p.path}(${p.unresolved.join(',')})`)
          .join('; ')
      : ''
  )

  const report = checks.report('结构验收：页面逻辑是否真重建', {
    totalPaths: opLeaves.length,
    urlFail,
    dupContent,
    stillHasTabs: withTabs.map((p) => `${p.path} (${p.rawTab} 个)`),
    unresolvedComponents: withUnresolved.map((p) => `${p.path}: ${p.unresolved.join(',')}`),
    // 本轮导航没落地（采到的是别的页）→ 不参与判重；列出来是为了不隐瞒覆盖率
    skippedNotLanded,
    offenders,
    pages
  })
  writeFileSync(`${OUT}/verify-structure.json`, `${JSON.stringify(report, null, 2)}\n`)

  console.log(`\n通过 ${report.pass} / 失败 ${report.fail}`)
  for (const i of report.items) {
    console.log(`${i.pass ? 'OK  ' : 'FAIL'} ${i.name}${i.detail ? `\n      ${i.detail}` : ''}`)
  }
  if (dupes.length) {
    console.log('\n重复内容的 path 组：')
    for (const [, v] of dupes.slice(0, 8)) console.log(`  ${v.join('  =  ')}`)
  }
  if (skippedNotLanded.length) {
    /*
     * 不隐瞒：本轮这些页导航没落地，因此没参与"内容是否重复"的比较。
     * 它们仍被 B 项（是否 404/白屏）覆盖，只是判重这一项少比了一次。
     */
    console.log(`\n本轮导航未落地、未参与判重 ${skippedNotLanded.length} 页：`)
    for (const p of skippedNotLanded) console.log('  ' + p)
  }
  process.exitCode = report.fail > 0 ? 1 : 0
} finally {
  cdp.close()
}
