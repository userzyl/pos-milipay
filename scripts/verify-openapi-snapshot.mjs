// 对比已提交 OpenAPI 快照与运行中服务的 /v3/api-docs（path+method 集合）。
// 用法：node scripts/verify-openapi-snapshot.mjs [http://127.0.0.1:8080/v3/api-docs]
import fs from 'node:fs';
const url = process.argv[2] || 'http://127.0.0.1:8080/v3/api-docs';
const snapshot = JSON.parse(fs.readFileSync(new URL('../docs/openapi/openapi-v1.json', import.meta.url), 'utf8'));
const response = await fetch(url);
if (!response.ok) { console.error('FETCH_FAIL', response.status); process.exit(2); }
const live = await response.json();
const ops = (doc) => {
  const set = new Set();
  for (const [path, item] of Object.entries(doc.paths || {})) {
    for (const method of Object.keys(item)) {
      if (['get', 'post', 'put', 'patch', 'delete'].includes(method)) set.add(method.toUpperCase() + ' ' + path);
    }
  }
  return set;
};
const a = ops(snapshot), b = ops(live);
const missing = [...a].filter(x => !b.has(x));
const added = [...b].filter(x => !a.has(x));
console.log(`snapshot=${a.size} live=${b.size} missing=${missing.length} added=${added.length}`);
missing.slice(0, 20).forEach(x => console.log('MISSING', x));
added.slice(0, 20).forEach(x => console.log('ADDED', x));
process.exit(missing.length || added.length ? 1 : 0);
