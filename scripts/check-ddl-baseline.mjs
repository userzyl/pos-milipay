// DDL 基线一致性门禁（P2-1 / 03 §8.1 门禁 6）：
// 基线 db/ddl/platform.sql 必须与增量迁移 V12/V16/V17 的最终结构一致；
// 禁止单列 tenant_id 唯一键（D-06/D-07 类问题）。
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ddl = fs.readFileSync(path.join(root, 'db/ddl/platform.sql'), 'utf8');
const failures = [];

// B3B-R2-P3-6：同一逻辑 schema 内 migration version 必须唯一，防止双 V27 被 Flyway 拒绝。
const flywayRoot = path.join(root, 'db/flyway');
for (const logical of fs.readdirSync(flywayRoot)) {
  const dir = path.join(flywayRoot, logical);
  if (!fs.statSync(dir).isDirectory()) continue;
  const versions = new Map();
  for (const file of fs.readdirSync(dir).filter(f => f.endsWith('.sql'))) {
    const match = file.match(/^V([^_]+)__/);
    if (!match) {
      failures.push(`${logical}/${file} 缺少 V<version>__ 前缀`);
      continue;
    }
    if (versions.has(match[1])) {
      failures.push(`${logical} migration version 重复 V${match[1]}: ${versions.get(match[1])} 与 ${file}`);
    } else {
      versions.set(match[1], file);
    }
  }
}

function table(name) {
  const start = ddl.indexOf(`CREATE TABLE \`${name}\``);
  if (start < 0) return '';
  const end = ddl.indexOf('ENGINE=', start);
  return ddl.slice(start, end < 0 ? ddl.length : end);
}

const reconSummary = table('recon_summary');
if (!reconSummary.includes('`uk_1` (`batch_no`,`tenant_id`,`mch_no`)')) {
  failures.push('recon_summary 缺少 uk_1(batch_no,tenant_id,mch_no)');
}
if (/UNIQUE KEY `uk_\d+` \(`tenant_id`\)/.test(reconSummary)) {
  failures.push('recon_summary 仍有单列 tenant_id 唯一键');
}
if (/UNIQUE KEY `uk_\d+` \(`mch_no`\)/.test(reconSummary)) {
  failures.push('recon_summary 仍有单列 mch_no 唯一键');
}

const splitReceiver = table('split_receiver');
if (/UNIQUE KEY `uk_\d+` \(`tenant_id`\)/.test(splitReceiver)) {
  failures.push('split_receiver 仍有单列 tenant_id 唯一键');
}

const settleOrder = table('settle_order');
for (const column of ['split_amount', 'penalty_and_arrears']) {
  if (!settleOrder.includes(`\`${column}\``)) {
    failures.push(`settle_order 缺少 ${column}`);
  }
}

const payoutOrder = table('payout_order');
for (const column of ['mch_no', 'account_no']) {
  if (!payoutOrder.includes(`\`${column}\``)) {
    failures.push(`payout_order 缺少 ${column}`);
  }
}

const abnormalOrder = table('abnormal_order');
if (!abnormalOrder.includes('`reason_code`')) {
  failures.push('abnormal_order 缺少 reason_code');
}

const reconDetail = table('recon_detail');
if (!reconDetail.includes('UNIQUE KEY `uk_2` (`settle_date`,`batch_no`,`dedup_key`)')) {
  failures.push('recon_detail 缺少业务幂等键 uk_2(settle_date,batch_no,dedup_key)');
}

if (failures.length) {
  console.error(`ddl baseline gate: ${failures.length} failure(s)`);
  failures.forEach(f => console.error('FAIL', f));
  process.exit(1);
}
console.log('ddl baseline gate: OK');
