// 对比已提交 OpenAPI 快照与运行中服务的 /v3/api-docs。
// 比对范围（F10 §12.1 / 12 §10.2 / AI-项目规则 §12.4）：
//   1) path + method 集合；
//   2) 每个 operation 的请求体 schema：递归解析 $ref / 数组 items / 嵌套对象，比较
//      字段名、类型、format 与 required；
//   3) 每个 operation 的响应码集合与响应 schema：同样递归比较（覆盖 Result<VO> 的 data 层）。
// 任一差异退出 1；用于 CI 阻断“只改代码不改契约快照”或静默删除/改类型/改必填。
// 用法：node scripts/verify-openapi-snapshot.mjs [http://127.0.0.1:8080/v3/api-docs] [snapshotPath]
// 第二个参数仅用于自验证/负向证明（用一份被篡改的快照跑门禁），默认 docs/openapi/openapi-v1.json。
import fs from 'node:fs';
import path from 'node:path';

const url = process.argv[2] || 'http://127.0.0.1:8080/v3/api-docs';
const snapshotPath = process.argv[3]
  ? path.resolve(process.argv[3])
  : new URL('../docs/openapi/openapi-v1.json', import.meta.url);
const snapshot = JSON.parse(fs.readFileSync(snapshotPath, 'utf8'));

let response;
try {
  response = await fetch(url);
} catch (e) {
  console.error('FETCH_FAIL', e?.cause?.code ?? e?.message ?? e);
  process.exit(2);
}
if (!response.ok) {
  console.error('FETCH_FAIL', response.status);
  process.exit(2);
}
const live = await response.json();

const METHODS = ['get', 'post', 'put', 'patch', 'delete'];
const MAX_DEPTH = 12;

/** 收集 operation：key = "METHOD /path"。 */
function operations(doc) {
  const map = new Map();
  for (const [path, item] of Object.entries(doc.paths || {})) {
    for (const method of Object.keys(item)) {
      if (METHODS.includes(method)) map.set(`${method.toUpperCase()} ${path}`, item[method]);
    }
  }
  return map;
}

function refName(schema) {
  return schema?.$ref ? schema.$ref.split('/').pop() : undefined;
}

/**
 * 递归 schema 签名：
 *   - $ref：解析后保留 ref 名并展开内容（环引用用 circular:Name 截断）；
 *   - 数组：展开 items；
 *   - 对象：字段名→签名 + required；
 *   - 原始类型：type[:format]。
 */
function schemaSignature(schema, doc, seen = new Set(), depth = 0) {
  if (!schema) return 'none';
  if (depth > MAX_DEPTH) return 'depth-limit';
  if (schema.$ref) {
    const name = refName(schema);
    if (seen.has(name)) return `circular:${name}`;
    const resolved = doc.components?.schemas?.[name];
    if (!resolved) return `unresolved:${name}`;
    return {
      ref: name,
      value: schemaSignature(resolved, doc, new Set([...seen, name]), depth + 1)
    };
  }
  return objectSignature(schema, doc, seen, depth);
}

function objectSignature(schema, doc, seen, depth) {
  if (schema.type === 'array') {
    return { array: schemaSignature(schema.items, doc, seen, depth + 1) };
  }
  if (schema.properties && Object.keys(schema.properties).length > 0) {
    const fields = {};
    for (const [name, prop] of Object.entries(schema.properties)) {
      fields[name] = schemaSignature(prop, doc, seen, depth + 1);
    }
    return { required: [...new Set(schema.required || [])].sort(), fields };
  }
  return schema.format ? `${schema.type}:${schema.format}` : String(schema.type ?? 'object');
}

function requestSignature(op, doc) {
  const schema = op?.requestBody?.content?.['application/json']?.schema;
  return schema ? schemaSignature(schema, doc) : null;
}

function responseSignature(op, doc) {
  const out = {};
  for (const [code, resp] of Object.entries(op?.responses || {})) {
    const schema = resp?.content?.['*/*']?.schema ?? resp?.content?.['application/json']?.schema;
    out[code] = schema ? schemaSignature(schema, doc) : null;
  }
  return out;
}

function describe(value) {
  if (value === null || value === undefined) return 'none';
  return typeof value === 'string' ? value : JSON.stringify(value);
}

/** 递归输出差异：$ref 改名、required 增删、字段增删、类型变化。 */
function diffSignatures(a, b, at, out, ignoreRootRef = false) {
  if (a === b) return;
  if (a === null || b === null || a === undefined || b === undefined
      || typeof a !== 'object' || typeof b !== 'object') {
    out.push(`  ~ ${at}: ${describe(a)} -> ${describe(b)}`);
    return;
  }
  if (!ignoreRootRef && a.ref !== b.ref) out.push(`  ~ ${at}.$ref: ${a.ref} -> ${b.ref}`);
  const ra = (a.required || []).join(',');
  const rb = (b.required || []).join(',');
  if (ra !== rb) out.push(`  ~ ${at}.required: [${ra}] -> [${rb}]`);
  if ('array' in a || 'array' in b) {
    diffSignatures(a.array, b.array, `${at}[]`, out);
  }
  if ('value' in a || 'value' in b) {
    diffSignatures(a.value, b.value, at, out);
  }
  const fa = a.fields || {};
  const fb = b.fields || {};
  for (const name of new Set([...Object.keys(fa), ...Object.keys(fb)])) {
    const child = at === 'body' || at === 'response' ? name : `${at}.${name}`;
    if (!(name in fa)) out.push(`  + ${child}: ${describe(fb[name])}`);
    else if (!(name in fb)) out.push(`  - ${child}: ${describe(fa[name])}`);
    else diffSignatures(fa[name], fb[name], child, out);
  }
}

const snapshotOps = operations(snapshot);
const liveOps = operations(live);
const missing = [...snapshotOps.keys()].filter(k => !liveOps.has(k));
const added = [...liveOps.keys()].filter(k => !snapshotOps.has(k));
const details = [];

for (const key of [...snapshotOps.keys()].filter(k => liveOps.has(k))) {
  const a = snapshotOps.get(key);
  const b = liveOps.get(key);

  const reqA = requestSignature(a, snapshot);
  const reqB = requestSignature(b, live);
  if (JSON.stringify(reqA) !== JSON.stringify(reqB)) {
    const refA = reqA?.ref ?? 'none';
    const refB = reqB?.ref ?? 'none';
    details.push(refA !== refB ? `BODY ${key}: ref ${refA} -> ${refB}` : `BODY ${key}: schema changed`);
    diffSignatures(reqA, reqB, 'body', details, true);
  }

  const respA = responseSignature(a, snapshot);
  const respB = responseSignature(b, live);
  const codesA = Object.keys(respA).sort();
  const codesB = Object.keys(respB).sort();
  if (JSON.stringify(codesA) !== JSON.stringify(codesB)) {
    details.push(`RESPONSE-CODES ${key}: [${codesA}] -> [${codesB}]`);
  }
  for (const code of codesA.filter(c => c in respB)) {
    if (JSON.stringify(respA[code]) !== JSON.stringify(respB[code])) {
      const refA = respA[code]?.ref ?? 'none';
      const refB = respB[code]?.ref ?? 'none';
      details.push(refA !== refB
        ? `RESPONSE ${key} ${code}: ref ${refA} -> ${refB}`
        : `RESPONSE ${key} ${code}: schema changed`);
      diffSignatures(respA[code], respB[code], 'response', details, true);
    }
  }
}

console.log(`snapshot=${snapshotOps.size} live=${liveOps.size} missing=${missing.length} added=${added.length} schemaDiffs=${details.length}`);
missing.slice(0, 20).forEach(x => console.log('MISSING', x));
added.slice(0, 20).forEach(x => console.log('ADDED', x));
details.slice(0, 120).forEach(x => console.log(x));

process.exit(missing.length || added.length || details.length ? 1 : 0);
