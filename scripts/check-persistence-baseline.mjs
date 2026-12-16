#!/usr/bin/env node
/**
 * 持久层存量守卫（rules/03「SQL 只写 mapper.xml」+ 只减不增）。
 *
 * 背景：全仓历史代码使用 `new Query<>` / `new Update<>` / `.last()` 条件构造，
 * 与项目规则不一致（TD-01）。整体重构超出单轮范围，故冻结基线并守卫"只减不增"：
 *   1) 任一已登记文件的计数不得高于基线；
 *   2) 基线中不存在的新文件计数必须为 0（新增代码必须走 mapper.xml）。
 *
 * 用法：node scripts/check-persistence-baseline.mjs
 * 基线：docs/ai/persistence-baseline.json（更新基线需评审并在 tech-debt 记录）
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const baselinePath = path.join(root, 'docs/ai/persistence-baseline.json');
const baseline = JSON.parse(fs.readFileSync(baselinePath, 'utf8'));

const ROOTS = ['pay-modules', 'pay-shared', 'pay-boot'];
const SKIP = /[\\/](target|test)[\\/]/;

function walk(dir, out) {
  if (!fs.existsSync(dir)) return;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === 'target' || entry.name === 'test') continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, out);
    else if (entry.name.endsWith('.java')) out.push(full);
  }
}

const files = [];
for (const r of ROOTS) walk(path.join(root, r), files);

const counts = {};
for (const file of files) {
  const rel = path.relative(root, file).replace(/\\/g, '/');
  if (SKIP.test(rel)) continue;
  const src = fs.readFileSync(file, 'utf8');
  const q = (src.match(/new\s+Query</g) || []).length;
  const u = (src.match(/new\s+Update</g) || []).length;
  const l = (src.match(/\.last\(/g) || []).length;
  if (q + u + l > 0) counts[rel] = q + u + l;
}

const failures = [];
for (const [file, count] of Object.entries(counts)) {
  const base = baseline.files[file];
  if (base === undefined) {
    failures.push(`NEW_VIOLATION ${file}: ${count}（新增文件必须为 0，请走 mapper.xml）`);
  } else if (count > base) {
    failures.push(`INCREASED ${file}: baseline=${base} now=${count}`);
  }
}

if (failures.length) {
  console.error(`persistence baseline gate: ${failures.length} failure(s)`);
  failures.slice(0, 50).forEach((f) => console.error('FAIL', f));
  process.exit(1);
}
const total = Object.values(counts).reduce((a, b) => a + b, 0);
console.log(`persistence baseline gate: OK (files=${Object.keys(counts).length}, occurrences=${total})`);
