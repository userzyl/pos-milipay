// 权限码三方快照门禁（F-02 / P1-2 / P2-8，03 §8.1 门禁 2）：
//   注解快照 ↔ OpenAPI 快照 ↔ 权限码注册迁移（page_ref 指向 08 页面）。
// 用法：
//   node scripts/check-permission-snapshot.mjs
//   node scripts/check-permission-snapshot.mjs http://127.0.0.1:18080/v3/api-docs
// 退出码：0 通过；1 不一致。
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const snapshotFile = path.join(root, 'docs/openapi/permission-snapshot.json');
const openapiFile = path.join(root, 'docs/openapi/openapi-v1.json');
const codesFile = path.join(root,
  'pay-shared/pay-contracts/src/main/java/com/pay/milipay/contracts/identity/PermissionCodes.java');
const flywayDir = path.join(root, 'db/flyway/platform');
const pageDoc = path.join(root, '开发文档-分层版/01-产品业务层/08-页面清单与交互规格.md');

const failures = [];
const snapshot = JSON.parse(fs.readFileSync(snapshotFile, 'utf8'));
const openapi = JSON.parse(fs.readFileSync(openapiFile, 'utf8'));

// 1) OpenAPI 快照与注解快照逐 operation 一致
for (const [key, code] of Object.entries(snapshot)) {
  const [method, ...rest] = key.split(' ');
  const p = rest.join(' ');
  const actual = openapi.paths?.[p]?.[method.toLowerCase()]?.['x-permission-code'];
  if (actual !== code) failures.push(`OPENAPI_DRIFT ${key}: snapshot=${code} openapi=${actual}`);
}

// 2) 每个真实码都在 PermissionCodes 注册，并在 Flyway 中登记（含 page_ref）
const codesSrc = fs.readFileSync(codesFile, 'utf8');
const registered = new Set([...codesSrc.matchAll(/String\s+[A-Z0-9_]+\s*=\s*"([^"]+)"/g)].map(m => m[1]));
const sql = fs.readdirSync(flywayDir).filter(f => f.endsWith('.sql'))
  .map(f => fs.readFileSync(path.join(flywayDir, f), 'utf8')).join('\n');
const pages = fs.readFileSync(pageDoc, 'utf8');
const real = [...new Set(Object.values(snapshot))].filter(c => c !== 'INTERNAL' && c !== 'PUBLIC');
// N-P2-6：一个权限码只允许对应一个 operation（一码一接口）。
const byCode = {};
for (const [key, code] of Object.entries(snapshot)) {
  if (code === 'INTERNAL' || code === 'PUBLIC') continue;
  (byCode[code] = byCode[code] || []).push(key);
}
for (const [code, keys] of Object.entries(byCode)) {
  if (keys.length > 1) {
    failures.push(`CODE_MULTI_OPERATION ${code}: ${keys.join(' | ')}`);
  }
}
for (const code of real) {
  if (!registered.has(code)) failures.push(`NOT_IN_PERMISSION_CODES ${code}`);
  if (!sql.includes(`'${code}'`)) failures.push(`NOT_IN_FLYWAY ${code}`);
}
const pageByCode = {};
for (const m of sql.matchAll(/\('([a-z0-9._]+)',[^\n]*?'(P-[A-Z]{2}-\d{2})'/g)) {
  pageByCode[m[1]] = m[2];
}
for (const m of sql.matchAll(/WHEN\s+'([a-z0-9._]+)'\s+THEN\s+'(P-[A-Z]{2}-\d{2})'/g)) {
  pageByCode[m[1]] = m[2];
}
for (const code of real) {
  const page = pageByCode[code];
  if (!page) {
    failures.push(`NO_PAGE_REF ${code}（08 页面映射缺失）`);
  } else if (!pages.includes(page)) {
    failures.push(`PAGE_NOT_IN_08 ${code} -> ${page}`);
  }
}

// 3) 可选：运行中实例与快照逐 operation 比对权限码
const url = process.argv[2];
if (url) {
  const response = await fetch(url);
  if (!response.ok) {
    failures.push(`FETCH_FAIL ${response.status}`);
  } else {
    const live = await response.json();
    for (const [key, code] of Object.entries(snapshot)) {
      const [method, ...rest] = key.split(' ');
      const p = rest.join(' ');
      const actual = live.paths?.[p]?.[method.toLowerCase()]?.['x-permission-code'];
      if (actual !== code) failures.push(`LIVE_DRIFT ${key}: snapshot=${code} live=${actual}`);
    }
  }
}

if (failures.length) {
  console.error(`permission snapshot gate: ${failures.length} failure(s)`);
  failures.slice(0, 60).forEach(f => console.error('FAIL', f));
  process.exit(1);
}
console.log(`permission snapshot gate: OK (codes=${real.length}, operations=${Object.keys(snapshot).length})`);
