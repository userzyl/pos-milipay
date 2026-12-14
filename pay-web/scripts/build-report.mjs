#!/usr/bin/env node
/**
 * 四端 dist 构建报告与红线校验（P3-13 / F13 §9、§10）。
 *
 * 校验项：
 * 1. dist/index.html 与 build-meta.json 存在，commit/version 四端一致；
 * 2. index.html 资源引用必须是指定前缀的绝对路径（禁止 './'）；
 * 3. 生产产物 *.map 数量为 0；
 * 4. 产物无敏感串（内网 IP、回环地址、密钥块、sourceMappingURL）；
 * 5. 体积预算：首屏 JS+CSS gzip ≤ 200 KiB、antdv chunk ≤ 120 KiB、单页 chunk ≤ 15 KiB。
 *
 * 用法：
 *   node scripts/build-report.mjs            # 校验并写 pay-web/build-report.json
 *   node scripts/build-report.mjs --out x.json
 *
 * 退出码：任一红线失败为 1；预算失败计入失败（F13 判定「体积达标」为必须项）。
 */
import { execFileSync } from 'node:child_process'
import { existsSync, readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs'
import { basename, dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { gzipSync } from 'node:zlib'

const webRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const APPS = [
    { app: 'op', base: '/admin/' },
    { app: 'sp', base: '/partner/' },
    { app: 'mch', base: '/mch/' },
    { app: 'dm', base: '/dm/' }
]
const KIB = 1024
const BUDGETS = {
    initialGzip: 200 * KIB,
    antdvGzip: 120 * KIB,
    pageChunkGzip: 15 * KIB
}

const SENSITIVE_PATTERNS = [
    { name: 'sourcemap-reference', re: /sourceMappingURL/g },
    { name: 'private-ip-10.x', re: /\b10\.\d{1,3}\.\d{1,3}\.\d{1,3}\b/g },
    { name: 'private-ip-192.168.x', re: /\b192\.168\.\d{1,3}\.\d{1,3}\b/g },
    { name: 'private-ip-172.16-31.x', re: /\b172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.\d{1,3}\b/g },
    { name: 'loopback-ip', re: /\b127\.0\.0\.1\b/g },
    // 裸词 localhost 会命中 axios 浏览器兜底字面量 `http://localhost`（无端口、不可达）；
    // 只拦截「带端口的本机地址」这类真实环境残留。
    { name: 'localhost-endpoint', re: /localhost:\d+/g },
    { name: 'app_secret', re: /app[_-]?secret/gi },
    { name: 'private-key-block', re: /-----BEGIN [A-Z ]*PRIVATE KEY-----/g },
    { name: 'aws-access-key', re: /\bAKIA[0-9A-Z]{16}\b/g },
    { name: 'stripe-live-key', re: /\bsk_live_[0-9a-zA-Z]{8,}/g }
]

const TEXT_EXT = new Set(['.js', '.mjs', '.css', '.html', '.json', '.svg', '.txt', '.map'])

function walk(dir, out = []) {
    for (const name of readdirSync(dir)) {
        const p = join(dir, name)
        const st = statSync(p)
        if (st.isDirectory()) walk(p, out)
        else out.push(p)
    }
    return out
}

function gzipSize(file) {
    return gzipSync(readFileSync(file), { level: 9 }).length
}

function rawSize(file) {
    return statSync(file).size
}

function readJson(file) {
    return JSON.parse(readFileSync(file, 'utf8'))
}

function currentCommit() {
    if (process.env.GIT_COMMIT) return process.env.GIT_COMMIT
    try {
        return execFileSync('git', ['rev-parse', 'HEAD'], {
            cwd: webRoot,
            encoding: 'utf8',
            stdio: ['ignore', 'pipe', 'ignore'],
            windowsHide: true
        }).trim()
    } catch {
        return 'unknown'
    }
}

function parseInitialAssets(html, base) {
    const assets = new Set()
    for (const m of html.matchAll(/(?:src|href)="([^"]+)"/g)) {
        const url = m[1]
        if (!url.startsWith(base)) continue
        if (!/\.(?:js|css)$/.test(url)) continue
        assets.add(url)
    }
    return [...assets]
}

const checks = []
function check(name, pass, detail) {
    checks.push({ name, pass, detail })
    if (!pass) process.exitCode = 1
}

const commit = currentCommit()
const apps = {}
const metaSeen = []

for (const { app, base } of APPS) {
    const dist = resolve(webRoot, 'apps', app, 'dist')
    const indexPath = join(dist, 'index.html')
    const metaPath = join(dist, 'build-meta.json')
    if (!existsSync(indexPath) || !existsSync(metaPath)) {
        check(
            `${app}:产物完整`,
            false,
            `缺少 ${!existsSync(indexPath) ? 'index.html' : 'build-meta.json'}`
        )
        apps[app] = { base, missing: true }
        continue
    }

    const html = readFileSync(indexPath, 'utf8')
    const meta = readJson(metaPath)
    metaSeen.push({ app, meta })

    const metaOk =
        meta.app === app &&
        meta.base === base &&
        typeof meta.commit === 'string' &&
        typeof meta.version === 'string' &&
        typeof meta.built_at === 'string'
    check(`${app}:build-meta 字段`, metaOk, JSON.stringify(meta))

    const initialUrls = parseInitialAssets(html, base)
    const absoluteOk =
        initialUrls.length > 0 &&
        initialUrls.every((u) => u.startsWith(base) && !u.includes('/./')) &&
        !/["'](?:src|href)="\.\//.test(html)
    check(`${app}:base 绝对路径`, absoluteOk, initialUrls.join(', '))

    const files = walk(dist)
    const rel = (p) => p.slice(dist.length + 1).replaceAll('\\', '/')
    const initialRel = new Set(initialUrls.map((u) => u.slice(base.length)))
    const initialFiles = initialUrls.map((u) => join(dist, u.slice(base.length)))

    const initialGzip = initialFiles.reduce((sum, f) => sum + gzipSize(f), 0)
    check(
        `${app}:首屏 JS+CSS gzip ≤ ${BUDGETS.initialGzip / KIB} KiB`,
        initialGzip <= BUDGETS.initialGzip,
        `${(initialGzip / KIB).toFixed(2)} KiB`
    )

    const antdvJs = files.filter(
        (f) => initialRel.has(rel(f)) && basename(f).startsWith('antdv-') && f.endsWith('.js')
    )
    const antdvGzip = antdvJs.reduce((sum, f) => sum + gzipSize(f), 0)
    check(
        `${app}:antdv chunk gzip ≤ ${BUDGETS.antdvGzip / KIB} KiB`,
        antdvJs.length > 0 && antdvGzip <= BUDGETS.antdvGzip,
        antdvJs.length ? `${(antdvGzip / KIB).toFixed(2)} KiB` : '未找到 antdv-*.js'
    )

    const lazyJs = files.filter((f) => f.endsWith('.js') && !initialRel.has(rel(f)))
    const lazy = lazyJs
        .map((f) => ({ file: rel(f), gzip: gzipSize(f) }))
        .sort((a, b) => b.gzip - a.gzip)
    const maxLazy = lazy[0] ?? { file: '-', gzip: 0 }
    check(
        `${app}:最大懒加载 chunk gzip ≤ ${BUDGETS.pageChunkGzip / KIB} KiB`,
        maxLazy.gzip <= BUDGETS.pageChunkGzip,
        `${maxLazy.file} ${(maxLazy.gzip / KIB).toFixed(2)} KiB`
    )

    const mapFiles = files.filter((f) => f.endsWith('.map'))
    check(`${app}:无 sourcemap`, mapFiles.length === 0, `${mapFiles.length} 个 .map`)

    const textHits = []
    for (const f of files) {
        const ext = f.slice(f.lastIndexOf('.'))
        if (!TEXT_EXT.has(ext)) continue
        if (statSync(f).size > 8 * 1024 * 1024) continue
        const text = readFileSync(f, 'utf8')
        for (const { name, re } of SENSITIVE_PATTERNS) {
            const count = [...text.matchAll(re)].length
            if (count > 0) textHits.push({ file: rel(f), pattern: name, count })
        }
    }
    check(
        `${app}:无敏感串`,
        textHits.length === 0,
        textHits.length === 0 ? '0 命中' : JSON.stringify(textHits)
    )

    const totalRaw = files.reduce((sum, f) => sum + rawSize(f), 0)
    apps[app] = {
        base,
        meta,
        assetCount: files.length,
        totalRaw,
        initial: initialUrls,
        initialGzip,
        antdvGzip,
        maxLazyChunk: maxLazy,
        topLazyChunks: lazy.slice(0, 5),
        mapCount: mapFiles.length,
        sensitiveHits: textHits
    }
}

const commits = new Set(metaSeen.map((m) => m.meta.commit))
const versions = new Set(metaSeen.map((m) => m.meta.version))
check('四端 commit 一致', commits.size === 1, [...commits].join(','))
check('四端 version 一致', versions.size === 1, [...versions].join(','))
check(
    'commit 与当前 HEAD 一致',
    commits.size === 1 && [...commits][0] === commit,
    `meta=${[...commits].join(',')} head=${commit}`
)

const builtAt = metaSeen.map((m) => m.meta.built_at).sort()
const report = {
    generated_at: new Date().toISOString(),
    commit,
    version: [...versions][0] ?? 'unknown',
    built_at_window: { first: builtAt[0] ?? null, last: builtAt.at(-1) ?? null },
    budgets: BUDGETS,
    apps,
    checks,
    pass: checks.every((c) => c.pass)
}

const outFlag = process.argv.indexOf('--out')
const outPath =
    outFlag > -1 ? resolve(process.argv[outFlag + 1]) : resolve(webRoot, 'build-report.json')
writeFileSync(outPath, `${JSON.stringify(report, null, 2)}\n`, 'utf8')

const lines = []
lines.push(`# 四端构建报告`)
lines.push('')
lines.push(`- 时间：${report.generated_at}`)
lines.push(`- commit：${report.commit}`)
lines.push(`- version：${report.version}`)
lines.push(`- build-meta 时间窗：${report.built_at_window.first} → ${report.built_at_window.last}`)
lines.push('')
lines.push(
    '| 端 | base | 资源数 | dist 原始 | 首屏 JS+CSS gzip | antdv gzip | 最大懒加载 chunk | .map | 敏感串 |'
)
lines.push('|---|---|---:|---:|---:|---:|---|---:|---:|')
for (const { app } of APPS) {
    const a = apps[app]
    if (!a || a.missing) {
        lines.push(`| ${app} | - | - | - | **缺产物** | - | - | - | - |`)
        continue
    }
    lines.push(
        `| ${app} | ${a.base} | ${a.assetCount} | ${(a.totalRaw / KIB).toFixed(1)} KiB | ` +
            `${(a.initialGzip / KIB).toFixed(2)} KiB | ${(a.antdvGzip / KIB).toFixed(2)} KiB | ` +
            `${a.maxLazyChunk.file} ${(a.maxLazyChunk.gzip / KIB).toFixed(2)} KiB | ${a.mapCount} | ${a.sensitiveHits.length} |`
    )
}
lines.push('')
const failed = checks.filter((c) => !c.pass)
lines.push(`结论：${failed.length === 0 ? '全部通过' : `${failed.length} 项失败`}`)
for (const f of failed) lines.push(`- FAIL ${f.name}：${f.detail}`)
lines.push('')
lines.push(`JSON：${outPath}`)

console.log(lines.join('\n'))
