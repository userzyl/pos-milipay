/**
 * 严格版英文审计：不做任何容器豁免，只在"确实是原始码列"时跳过。
 * 用途：交叉验证宽松版审计是否把真问题一起豁免掉了。
 */
import { readFileSync, writeFileSync } from 'node:fs'
import { Cdp } from './cdp.mjs'
const PORT = process.argv[2] ?? '5299'
const cdp = await Cdp.connect()
const T = JSON.parse(readFileSync('D:/Projects/pos-milipay/docs/refactor-v7/04-目标路由清单.json', 'utf8'))
try {
  await cdp.send('Network.enable')
  await cdp.send('Network.clearBrowserCache')
  await cdp.goto(`http://127.0.0.1:${PORT}/admin/login`, 2200)
  await cdp.eval('localStorage.clear()')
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
    const found = await cdp.eval(`(() => {
      const main = document.querySelector('#pay-console-content');
      if (!main) return [];
      // 严格：只跳过明确标注的原始码单元，不跳过任何说明容器
      const ENUM = /\\b[A-Z][A-Z0-9]*(_[A-Z0-9]+)+\\b|\\b(ENABLED|DISABLED|ACTIVE|ONLINE|OFFLINE|MAINTAIN|SUCCESS|FAILED|PENDING|RUNNING|PLANNED|FINISHED|UNKNOWN|PROCESSING|CLOSED|INIT|PAYING|SUSPENDED|WARNING|EFFECTIVE|TRIAL)\\b/;
      const out = new Set();
      const walk = (n) => {
        if (n.nodeType === 3) {
          const t = (n.textContent || '').trim();
          if (t && t.length < 60 && ENUM.test(t)) {
            const host = n.parentElement;
            const raw = host && (host.hasAttribute('data-raw-code') || host.classList.contains('cell-raw') || host.closest('[data-raw-code], .cell-raw'));
            if (!raw) out.add(t);
          }
        } else if (n.nodeType === 1 && !/^(SCRIPT|STYLE|CODE|PRE)$/.test(n.tagName)) {
          n.childNodes.forEach(walk);
        }
      };
      walk(main);
      return [...out].slice(0, 10);
    })()`)
    if (found.length) hits.push({ path: leaf.path, label: leaf.label, values: found })
  }
  console.log(`严格审计（无容器豁免）: ${hits.length} / ${T.ends.op.leaves.length} 页仍有英文`)
  for (const h of hits) console.log(`  ${h.path}  ${h.label}: ${JSON.stringify(h.values)}`)
  writeFileSync('docs/refactor-v7/audit-english-strict.json', JSON.stringify({ total: hits.length, hits }, null, 2))
} finally { cdp.close() }
