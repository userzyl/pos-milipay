// 从 Controller 注解生成权限码快照，并同步 docs/openapi/openapi-v1.json 的 x-permission-code。
// 用法：node scripts/sync-permission-snapshot.mjs
// 输出：docs/openapi/permission-snapshot.json（method+path -> code）
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const webDir = path.join(root, 'pay-boot/src/main/java/com/pay/milipay/boot/web');
const openapiFile = path.join(root, 'docs/openapi/openapi-v1.json');
const snapshotFile = path.join(root, 'docs/openapi/permission-snapshot.json');

const MAPPING = /@(?:[A-Za-z0-9_.]+\.)?(Get|Post|Put|Patch|Delete)Mapping\s*\(\s*(?:value\s*=\s*)?"([^"]+)"/g;
const CLASS_MAPPING = /@(?:[A-Za-z0-9_.]+\.)?RequestMapping\s*\(\s*(?:value\s*=\s*)?"([^"]+)"/;

function walk(dir, out) {
  if (!fs.existsSync(dir)) return;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, out);
    else if (entry.name.endsWith('Controller.java')) out.push(full);
  }
}

function controllerFiles() {
  const out = [];
  walk(path.join(root, 'pay-modules'), out);
  walk(path.join(root, 'pay-boot/src/main/java'), out);
  return out.filter(f => fs.readFileSync(f, 'utf8').includes('@RestController'));
}

function parseController(file) {
  const src = fs.readFileSync(file, 'utf8');
  if (!src.includes('@RestController')) return [];
  const classBase = src.match(CLASS_MAPPING)?.[1] || '';
  const entries = [];
  let m;
  MAPPING.lastIndex = 0;
  while ((m = MAPPING.exec(src)) !== null) {
    const method = m[1].toUpperCase();
    const raw = m[2];
    // 只取该映射到方法签名之间的注解，避免跨方法误配
    const nextPublic = src.indexOf('public ', m.index);
    const block = src.slice(m.index, nextPublic > 0 ? nextPublic : m.index + 400);
    const perm = block.match(/@(?:[A-Za-z0-9_.]+\.)?RequirePermission\s*\(\s*(?:[A-Za-z0-9_.]+\.)?PermissionCodes\.([A-Z0-9_]+)/);
    const full = join(classBase, raw);
    entries.push({ method, path: full, constant: perm ? perm[1] : null });
  }
  return entries;
}

function join(base, p) {
  if (!base) return p;
  return (base.endsWith('/') ? base.slice(0, -1) : base) + (p.startsWith('/') ? p : '/' + p);
}

const permConsts = {};
const codesSrc = fs.readFileSync(path.join(root,
  'pay-shared/pay-contracts/src/main/java/com/pay/milipay/contracts/identity/PermissionCodes.java'), 'utf8');
for (const x of codesSrc.matchAll(/String\s+([A-Z0-9_]+)\s*=\s*"([^"]+)"/g)) {
  permConsts[x[1]] = x[2];
}

const mapping = new Map();
for (const file of controllerFiles()) {
  for (const e of parseController(file)) {
    mapping.set(`${e.method} ${e.path}`, e.constant ? permConsts[e.constant] : null);
  }
}

const doc = JSON.parse(fs.readFileSync(openapiFile, 'utf8'));
// 注解中新增、OpenAPI 快照尚未收录的 operation：补最小合法 operation，保证门禁可比对。
for (const [key, code] of mapping.entries()) {
  const [method, ...rest] = key.split(' ');
  const p = rest.join(' ');
  if (doc.paths[p]?.[method.toLowerCase()]) continue;
  doc.paths[p] = doc.paths[p] || {};
  doc.paths[p][method.toLowerCase()] = {
    tags: [p.split('/')[2] || 'admin'],
    summary: `${method} ${p}`,
    operationId: method.toLowerCase() + p.replace(/[^a-zA-Z0-9]/g, '_'),
    responses: Object.fromEntries([
      ['200', { description: 'OK' }],
      ['400', { description: '参数或业务校验失败' }],
      ['401', { description: '未认证或签名无效' }],
      ['403', { description: '无权限或 IP 不在白名单' }],
      ['404', { description: '资源不存在或越权同形返回' }],
      ['429', { description: '限流或配额超限' }],
      ['500', { description: '系统内部错误' }]
    ]),
    'x-tenant-scope': 'PLATFORM',
    'x-permission-code': code || 'INTERNAL',
    'x-idempotency': 'NONE',
    'x-audit-action': 'CREATE'
  };
}
const snapshot = {};
for (const [p, item] of Object.entries(doc.paths)) {
  for (const method of Object.keys(item)) {
    if (!['get', 'post', 'put', 'patch', 'delete'].includes(method)) continue;
    const key = `${method.toUpperCase()} ${p}`;
    let code = mapping.get(key);
    if (code === undefined || code === null) {
      // 注解未覆盖的方法按族给默认值；管理面缺码由 PermissionCoverageTest 拦截。
      code = p.startsWith('/v1/callback/') || p === '/v1/helper/ping' ? 'PUBLIC' : 'INTERNAL';
    }
    item[method]['x-permission-code'] = code;
    snapshot[key] = code;
  }
}

fs.writeFileSync(openapiFile, JSON.stringify(doc, null, 2) + '\n');
fs.writeFileSync(snapshotFile, JSON.stringify(snapshot, Object.keys(snapshot).sort(), 2) + '\n');
const counts = {};
for (const v of Object.values(snapshot)) counts[v] = (counts[v] || 0) + 1;
console.log('operations', Object.keys(snapshot).length, counts);
