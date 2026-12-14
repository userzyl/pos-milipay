/**
 * 对外 OpenAPI 快照：把仓库契约复制到商户端静态目录，并抹掉本机地址。
 *
 * 为什么不在构建时直接 copy：
 * - 产物扫描会拒绝 `127.0.0.1` / `localhost`，开发环境的 server 段不能原样上线；
 * - 快照需要可重复生成，避免“手拷一次、以后漂移”。
 *
 * 用法：node scripts/snapshot-openapi.mjs
 */
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const source = resolve(here, '../../docs/openapi/openapi-v1.json')
const target = resolve(here, '../apps/mch/public/openapi/v1.json')

const raw = readFileSync(source, 'utf8')
const spec = JSON.parse(raw)

if (Array.isArray(spec.servers)) {
    spec.servers = spec.servers.map((server) => ({
        ...server,
        url: String(server.url ?? '').replace(
            /https?:\/\/(127\.0\.0\.1|localhost)(:\d+)?/g,
            'https://api.example.com'
        )
    }))
}

const text = JSON.stringify(spec, null, 1)
    .replace(/https?:\/\/(127\.0\.0\.1|localhost)(:\d+)?/g, 'https://api.example.com')
    .replace(/\b127\.0\.0\.1\b/g, 'api.example.com')

mkdirSync(dirname(target), { recursive: true })
writeFileSync(target, text)
console.log(`openapi snapshot -> ${target} (${(Buffer.byteLength(text) / 1024).toFixed(1)} KiB)`)
