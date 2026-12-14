#!/usr/bin/env node
/**
 * 前端 API ↔ 后端 Controller 契约扫描（验证工具，不接 CI）。
 *
 * 三层：
 *  L1 路径：apps/<端>/src/api 下的 .ts（排除 fixtures / *.test.ts）的 /v1 字面量
 *           ↔ pay-modules 下的 Java @*Mapping 路径（含 {var} 通配），按 method + 段匹配。
 *  L2 入参：前端 http.post/put/patch 第二个实参里的对象键，对照后端同名 Request/Command record 的字段（提示级）。
 *  L3 返回：前端 `http.get<Type>` 的 Type，对照后端 VO/View record 的字段（提示级）。
 *
 * L2/L3 为**静态提示**，可能存在误报（继承/DTO 嵌套/构建器写法），需人工判读；
 * 只有 L1 是硬结论。脚本只输出报告，不修改任何文件。
 *
 * 用法：node pay-web/scripts/contract-scan.mjs [--json <out>]
 * 运行目录任意；内部基于脚本自身位置解析仓库根。
 */
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const HERE = path.dirname(fileURLToPath(import.meta.url))
const WEB = path.resolve(HERE, '..')                 // pay-web
const ROOT = path.resolve(WEB, '..')                 // 仓库根
const API_DIRS = ['op', 'sp', 'mch', 'dm'].map((e) => path.join(WEB, 'apps', e, 'src', 'api'))
const MODULES = path.join(ROOT, 'pay-modules')

const METHODS = { get: 'GET', post: 'POST', put: 'PUT', patch: 'PATCH', delete: 'DELETE' }

function walk(dir, exts, out = []) {
  if (!fs.existsSync(dir)) return out
  for (const name of fs.readdirSync(dir)) {
    const p = path.join(dir, name)
    const st = fs.statSync(p)
    if (st.isDirectory()) {
      if (name === 'fixtures' || name === 'node_modules') continue
      walk(p, exts, out)
    } else if (exts.some((e) => name.endsWith(e))) {
      out.push(p)
    }
  }
  return out
}

const rel = (p) => path.relative(ROOT, p).replace(/\\/g, '/')

// ---------------------------------------------------------------- L1 后端路径表
function scanBackend() {
  const routes = []
  for (const file of walk(MODULES, ['.java'])) {
    const src = fs.readFileSync(file, 'utf8')
    // 类级 @RequestMapping 前缀（本仓仅少数 controller 使用）
    const cls = src.match(/@RequestMapping\(\s*"([^"]+)"\s*\)/)
    const prefix = cls ? cls[1] : ''
    const re = /@(Get|Post|Put|Patch|Delete)Mapping\(\s*"([^"]+)"\s*\)/g
    let m
    while ((m = re.exec(src))) {
      const method = METHODS[m[1].toLowerCase()]
      const raw = prefix ? prefix + m[2] : m[2]
      routes.push({ method, path: raw, file: rel(file), line: src.slice(0, m.index).split('\n').length })
    }
  }
  return routes
}

/** 把 /v1/admin/logs/{category} 变成可匹配正则（{var} 匹配任一非空段）。 */
function toRegex(tpl) {
  const escaped = tpl.replace(/[.*+?^${}()|[\]\\]/g, (c) => (c === '{' ? '\u0000' : c === '}' ? '\u0001' : '\\' + c))
  const body = escaped.replace(/\u0000[^\u0001]*\u0001/g, '[^/]+')
  return new RegExp('^' + body + '$')
}

// ---------------------------------------------------------------- L1 前端路径表
function scanFrontend() {
  const calls = []
  for (const dir of API_DIRS) {
    for (const file of walk(dir, ['.ts'])) {
      if (file.endsWith('.test.ts')) continue
      const src = fs.readFileSync(file, 'utf8')
      // 逐个 http.<method> 调用块内取第一个 '/v1/...' 字面量（含模板变量）
      const re = /http\.(get|post|put|patch|delete)\s*</g
      let m
      while ((m = re.exec(src))) {
        const method = METHODS[m[1]]
        // 只在 http.<method> 所在行取路径字面量。原实现用固定 600 字符窗口，
        // 会跨越函数边界抓到下一个函数的路径，产生错误归因（如 submitExport
        // 的 http.post(withQuery(path,...)) 被抓成下一行 fetchExportTask 的
        // GET /export/{no}，误报成 POST 断链）。同行无字面量即跳过，不越界。
        const lineEnd = src.indexOf('\n', m.index)
        const tail = src.slice(m.index, lineEnd < 0 ? src.length : lineEnd)
        const pm = tail.match(/['"`](\/v1\/[^'"`]*)['"`]/)
        if (!pm) continue
        const raw = pm[1]
        calls.push({
          method,
          path: raw,
          file: rel(file),
          line: src.slice(0, m.index).split('\n').length,
          dynamic: /\$\{/.test(raw)
        })
      }
    }
  }
  return calls
}

function matchRoute(call, routes) {
  // 查询串不属于路径：如 `/definition/disable?${query.toString()}` 要先剥掉 `?...`
  // 再做段匹配，否则整个 URL 被当成一个含 ${} 的怪路径，误报成断链。
  const q = call.path.indexOf('?')
  const base = q >= 0 ? call.path.slice(0, q) : call.path
  if (call.dynamic || base !== call.path) {
    // 模板路径：把 ${...} 段（包括整段查询串）当作通配
    const tpl = base.replace(/\$\{[^}]*\}/g, '{var}')
    const rx = toRegex(tpl)
    return routes.find((r) => r.method === call.method && rx.test(r.path))
  }
  const exact = routes.find((r) => r.method === call.method && r.path === call.path)
  if (exact) return exact
  // 前端静态路径可能命中后端通配路由：如 /v1/mch/entity/mch_change 命中
  // 后端 @PostMapping("/v1/mch/entity/{type}")。精确匹配失败后，把后端路由
  // 的 {var} 转成正则去匹配前端静态路径，避免把合法调用误报为断链。
  // 注意方向：后端模板含 {var}，前端是具体值，必须用后端模板生成正则。
  return routes.find((r) => {
    if (r.method !== call.method || !r.path.includes('{')) return false
    return toRegex(r.path).test(base)
  })
}

// ---------------------------------------------------------------- L2/L3 字段提示
function scanFields() {
  const notes = []
  for (const dir of API_DIRS) {
    for (const file of walk(dir, ['.ts'])) {
      if (file.endsWith('.test.ts')) continue
      const src = fs.readFileSync(file, 'utf8')
      // 后端 record/DTO 字段：本仓多为 record(...) 或 class 字段声明
      // 提示级：列出前端 POST/PUT body 中的字面量对象键，供人工与后端 record 对照
      const re = /http\.(post|put|patch)\s*<[^>]*>\(\s*'[^']+'\s*,\s*\{([^}]*)\}/g
      let m
      while ((m = re.exec(src))) {
        const keys = [...m[2].matchAll(/([A-Za-z_][A-Za-z0-9_]*)\s*:/g)].map((x) => x[1])
        if (keys.length) {
          notes.push({
            kind: 'L2-body',
            file: rel(file),
            line: src.slice(0, m.index).split('\n').length,
            keys
          })
        }
      }
      // 返回类型名提示
      const gr = /http\.get<\s*([A-Za-z_][A-Za-z0-9_]*(?:\[\])?)\s*>/g
      let g
      while ((g = gr.exec(src))) {
        notes.push({
          kind: 'L3-return',
          file: rel(file),
          line: src.slice(0, g.index).split('\n').length,
          type: g[1]
        })
      }
    }
  }
  return notes
}

// ---------------------------------------------------------------- 主流程
const backend = scanBackend()
const frontend = scanFrontend()
const fields = scanFields()

const broken = []
const okRoutes = []
for (const call of frontend) {
  const hit = matchRoute(call, backend)
  if (hit) okRoutes.push({ ...call, matched: hit })
  else broken.push(call)
}

const dynamicCalls = frontend.filter((c) => c.dynamic)

const summary = {
  backendRoutes: backend.length,
  frontendCalls: frontend.length,
  matched: okRoutes.length,
  broken: broken.length,
  dynamicCalls: dynamicCalls.length,
  fieldNotes: fields.length
}

let jsonOut = null
const ji = process.argv.indexOf('--json')
if (ji >= 0) jsonOut = process.argv[ji + 1]

if (jsonOut) {
  fs.writeFileSync(jsonOut, JSON.stringify({ summary, broken, dynamicCalls, fields }, null, 2), 'utf8')
}

console.log('=== 前端 API ↔ 后端契约扫描 ===')
console.log(`后端路由 ${summary.backendRoutes} 条 / 前端调用 ${summary.frontendCalls} 处`)
console.log(`匹配 ${summary.matched} / 断链 ${summary.broken} / 动态路径 ${summary.dynamicCalls} / 字段提示 ${summary.fieldNotes}`)

if (broken.length) {
  console.log('\n--- L1 断链（硬结论：后端无对应端点）---')
  for (const b of broken) console.log(`  ${b.method} ${b.path}  @ ${b.file}:${b.line}`)
}
if (dynamicCalls.length) {
  console.log('\n--- 动态路径（已按通配匹配，仅提示核参）---')
  for (const d of dynamicCalls) console.log(`  ${d.method} ${d.path}  @ ${d.file}:${d.line}`)
}
if (fields.length) {
  console.log('\n--- L2/L3 字段提示（需人工与后端 record 对照，非硬结论）---')
  for (const f of fields) {
    if (f.kind === 'L2-body') console.log(`  body @ ${f.file}:${f.line} -> { ${f.keys.join(', ')} }`)
    else console.log(`  return @ ${f.file}:${f.line} -> ${f.type}`)
  }
}
if (jsonOut) console.log(`\nJSON 已写入 ${jsonOut}`)

// L1 断链非零时以退出码 1 结束，便于人工巡检（不接 CI）
process.exitCode = broken.length ? 1 : 0
