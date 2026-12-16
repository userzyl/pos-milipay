// 真实 MySQL DDL 门禁（P2-1 / P1-5）：
//   1) 空库应用全部 V 迁移（当前 V1–V42）必须成功（尤其分区表唯一键不得触发 ERROR 1503）；
//   2) 基线 db/ddl/platform.sql 建库结果必须与迁移结果 schema 一致（列/索引 diff=0）。
// 用法：PAY_DDL_HOST=127.0.0.1 PAY_DDL_PORT=3307 node scripts/check-ddl-mysql.mjs
// 退出码：0 通过；1 不一致；2 MySQL 不可用/执行失败。
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const host = process.env.PAY_DDL_HOST || '127.0.0.1';
const port = process.env.PAY_DDL_PORT || '3306';
const user = process.env.PAY_DDL_USER || 'root';
const password = process.env.PAY_DDL_PASSWORD || '';
const baseDb = 'mili_pay_ddl_base';
const flyDb = 'mili_pay_ddl_fly';

function mysql(args, input) {
  return execFileSync('mysql', [
    `-h${host}`, `-P${port}`, `-u${user}`,
    ...(password ? [`-p${password}`] : []),
    '--default-character-set=utf8mb4', ...args
  ], { input, encoding: 'utf8', stdio: ['pipe', 'pipe', 'pipe'] });
}

function applySql(db, file) {
  mysql([db], fs.readFileSync(path.join(root, file), 'utf8'));
}

function query(db, sql) {
  return mysql(['-N', '-B', db, '-e', sql]).trim();
}

try {
  mysql(['-e', 'SELECT 1']);
} catch (e) {
  console.error('MYSQL_UNAVAILABLE', e.stderr || e.message);
  process.exit(2);
}

for (const db of [baseDb, flyDb]) {
  mysql(['-e', `DROP DATABASE IF EXISTS \`${db}\`; CREATE DATABASE \`${db}\` CHARACTER SET utf8mb4;`]);
}

try {
  applySql(baseDb, 'db/ddl/platform.sql');
  const migrations = fs.readdirSync(path.join(root, 'db/flyway/platform'))
    .filter(f => /^V\d+.*\.sql$/.test(f)).sort();
  for (const file of migrations) {
    applySql(flyDb, path.join('db/flyway/platform', file));
  }
} catch (e) {
  console.error('MIGRATION_EXECUTION_FAILED');
  console.error(e.stderr || e.message);
  process.exit(2);
}

const columnsSql = (db) => `
  SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE,
         IFNULL(COLUMN_DEFAULT,'<NULL>'), EXTRA
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA='${db}'
  ORDER BY TABLE_NAME, ORDINAL_POSITION`;
const indexesSql = (db) => `
  SELECT TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX, COLUMN_NAME, NON_UNIQUE, INDEX_TYPE
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA='${db}'
  ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX`;

const baseCols = query(baseDb, columnsSql(baseDb));
const flyCols = query(flyDb, columnsSql(flyDb));
const baseIdx = query(baseDb, indexesSql(baseDb));
const flyIdx = query(flyDb, indexesSql(flyDb));

const failures = [];
if (baseCols !== flyCols) {
  const a = new Set(baseCols.split('\n'));
  const b = new Set(flyCols.split('\n'));
  for (const x of a) if (!b.has(x)) failures.push(`COLS_ONLY_IN_BASE ${x}`);
  for (const x of b) if (!a.has(x)) failures.push(`COLS_ONLY_IN_MIGRATION ${x}`);
}
if (baseIdx !== flyIdx) {
  const a = new Set(baseIdx.split('\n'));
  const b = new Set(flyIdx.split('\n'));
  for (const x of a) if (!b.has(x)) failures.push(`IDX_ONLY_IN_BASE ${x}`);
  for (const x of b) if (!a.has(x)) failures.push(`IDX_ONLY_IN_MIGRATION ${x}`);
}

mysql(['-e', `DROP DATABASE IF EXISTS \`${baseDb}\`; DROP DATABASE IF EXISTS \`${flyDb}\`;`]);

if (failures.length) {
  console.error(`ddl mysql gate: ${failures.length} difference(s)`);
  failures.slice(0, 80).forEach(f => console.error('FAIL', f));
  process.exit(1);
}
console.log('ddl mysql gate: OK (baseline schema == all V migrations)');
