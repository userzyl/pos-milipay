/**
 * 全站英文枚举审计（v2 · 修正漏检）。
 *
 * v1 的缺陷（用户截图直接指出）：正则要求"必须包含下划线"，
 * 于是 `WECHAT` / `RESTAURANT` / `LIFE` / `BANNED` 这类**纯大写单词**全部漏检，
 * 输出假的 0 违规。v2 改为：连续 3+ 个大写字母组成的整词即判定为枚举码。
 *
 * 故意保留（不算违规，见 EXEMPT）：
 *   1. `data-raw-code` / `.cell-raw` 单元格 —— 渠道原始状态，排障要拿原码对文档
 *   2. 说明容器里的举例（flow__desc / hint / foot-note 等）
 *   3. 单号/编码本身（PAY2026... / WXPAY 作为渠道编码主键）
 */
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import { Cdp } from './cdp.mjs'

const PORT = process.argv[2] ?? '5299'
const cdp = await Cdp.connect()
const T = JSON.parse(readFileSync('D:/Projects/pos-milipay/docs/refactor-v7/04-目标路由清单.json', 'utf8'))

const AUDIT = `(() => {
  const main = document.querySelector('#pay-console-content');
  if (!main) return [];
  /*
   * 判定规则：
   * - 连续 3 个及以上大写字母/数字组成的**整词**（前后不能紧跟字母）→ 枚举码
   * - 例外：紧贴数字的编号（如 PAY202612070001）不算，那是业务单号
   */
  const CODE = /(?:^|[^A-Za-z])([A-Z][A-Z0-9_]{2,})(?![A-Za-z0-9])/g;
  const EXEMPT_CLS = /\\.(flow__desc|hint|foot-note|create__note-body|map-band__hint|page__info|cell-raw)/;
  const out = new Set();
  const walk = (n) => {
    if (n.nodeType === 3) {
      const t = (n.textContent || '').trim();
      if (!t || t.length > 60) return;
      const host = n.parentElement;
      if (!host) return;
      if (host.closest?.('[data-raw-code], .cell-raw')) return;
      if (EXEMPT_CLS.test(String(host.className || ''))) return;
      const m = t.match(CODE);
      if (m) {
        for (const raw of m) {
          // 正则会把包裹的中文括号/顿号/引号留在捕获里，先剥离再判定
          const tok = raw.replace(/^[^A-Z]+/, '').trim();
          // 纯编号（含 4+ 位连续数字）视为业务单号，不算枚举
          if (/\\d{4,}/.test(tok)) continue;
          /*
           * ── 业务标识符白名单 ────────────────────────────────────────
           * 下面这些**故意不翻译**。它们不是"枚举值"，而是业务的稳定标识
           * 或行业标准缩写；翻译会破坏可追溯性：
           *
           *   WXPAY/ALIPAY/UNIONPAY/DCEP  渠道编码（channel_code）——
           *       写进历史交易、对账文件、审计日志，是排障的定位键。
           *       中文名在紧邻的「渠道名称」列已有。
           *   CNY/USD                     货币代码（ISO 4217）。
           *   MCC                         商户类别码（银联/卡组织标准）。
           *   ICP/EDI                     资质备案的监管正式名称，须与备案文件一致。
           *   SLA                         服务等级协议（业界通用缩写）。
           *   API/ID/JSON/HTTP/...        技术术语。
           *   XXX                         占位/脱敏标记。
           *
           * 判据是"这个词是否出现在监管/对账文件里"——出现就必须保留原样。
           * 新增请附理由，不要为了过审计而加白名单。
           */
          const BIZ_IDENTIFIER =
            /^(WXPAY|ALIPAY|UNIONPAY|DCEP|CNY|USD|MCC|ICP|EDI|SLA|XXX|API|ID|JSON|HTTP|HTTPS|URL|TOTP|MFA|CSV|PDF|GET|POST|PUT|DELETE|PATCH|APP)$/;
          if (BIZ_IDENTIFIER.test(tok)) continue;
          // 号源/证书等带后缀的编号（-Z001、5A3E、7A02）属业务单号
          if (/^[0-9A-F]{4,}$/.test(tok)) continue;
          /*
           * 复合编号被切出来的片段：SRC-WXPAY-Z001 在遇到连字符时会切出
           * -Z001 / -CNY / -PLATFORM 这类残片。它们不是枚举，
           * 是编号的一部分（号源号、账户号），保留原样才能对上台账。
           * 注意：本段代码在模板字符串内，注释里不能用反引号。
           */
          if (/^-[A-Z0-9]+$/.test(tok)) continue;
          /*
           * 编号/指纹的碎片：证书序列号（5A3E/C1D4）、号源号后缀（Z001）
           * 被连字符或空格切断后剩下的片段。特征是"字母+数字混合且含数字"，
           * 而真正的枚举码（ENABLED/PLATFORM）不含数字。
           */
          if (/[0-9]/.test(tok) && /^[A-Z0-9]+$/.test(tok)) continue;
          /*
           * 编号前缀被切出来的片段：MAP-002 的 MAP、ACC-PLATFORM-CNY 的 ACC/PLATFORM。
           * 判据：整词出现在形如 XX-数字 的编号里。这类是台账主键，须与文件一致。
           */
          if (/^(MAP|ACC|MCH|SP|DM|AP|DA|PAY|SRC|T)$/.test(tok)) continue;

          out.add(tok);
        }
      }
    } else if (n.nodeType === 1 && !/^(SCRIPT|STYLE|CODE|PRE)$/.test(n.tagName)) {
      n.childNodes.forEach(walk);
    }
  };
  walk(main);
  main.querySelectorAll('option').forEach(o => {
    /*
     * option 也要查（筛选下拉曾长期漏检），但同样尊重"刻意保留原始码"的标记：
     * 渠道选择器里「微信支付（WXPAY）」的编码是标识符，翻译后无法区分同名渠道。
     */
    if (o.hasAttribute?.('data-raw-code') || o.closest?.('[data-raw-code], .cell-raw')) return;
    const t = (o.textContent || '').trim();
    if (!t) return;
    const m = t.match(CODE);
    if (m) for (const raw of m) {
      const tok = raw.replace(/^[^A-Z]+/, '').trim();
      if (/\\d{4,}/.test(tok)) continue;
      if (/^(WXPAY|ALIPAY|UNIONPAY|DCEP|CNY|USD|MCC|ICP|EDI|SLA|XXX|API|ID|JSON|HTTP|HTTPS|URL|APP)$/.test(tok)) continue;
      out.add('[option] ' + tok);
    }
  });
  return [...out].slice(0, 16);
})()`

try {
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/login`, 2200)
  // localStorage.clear() 必须在已加载的 http 页面上执行；若当前标签页是 about:blank
  // 或 chrome:// 页，会抛 SecurityError（实测踩过）。
  await cdp.eval('try { localStorage.clear() } catch (e) {}')
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/login`, 1800)
  await cdp.typeInto('input', 'PLATFORM', { index: 0 })
  await cdp.typeInto('input', 'admin', { index: 1 })
  await cdp.typeInto('input', 'Mili@2026', { index: 2 })
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if (b) await cdp.clickAt(b.x, b.y)
  await cdp.waitFor('!location.pathname.includes("login")', { timeout: 15000 })

  const hits = []
  for (const leaf of T.ends.op.leaves) {
    await cdp.goto('about:blank', 100)
    await cdp.goto(`http://127.0.0.1:${PORT}${leaf.path}`, 900)
    await cdp.waitFor('document.body.innerText.length > 300', { timeout: 6000 }).catch(() => {})
    // P0-4 改弹窗后，详情内容在弹层里，也要一起审
    const found = await cdp.eval(AUDIT)
    if (found.length) hits.push({ path: leaf.path, label: leaf.label, values: found })
  }
  mkdirSync('docs/refactor-v7', { recursive: true })
  writeFileSync('docs/refactor-v7/audit-english.json', JSON.stringify({ at: new Date().toISOString(), total: hits.length, hits }, null, 2))
  console.log(`发现英文枚举展示的页面: ${hits.length} / ${T.ends.op.leaves.length}`)
  for (const h of hits) console.log(`  ${h.path}  ${h.label}: ${JSON.stringify(h.values)}`)
} finally {
  cdp.close()
}
