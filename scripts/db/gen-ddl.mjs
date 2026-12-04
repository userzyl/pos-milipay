#!/usr/bin/env node
/**
 * 从 02/26 全量表结构文档生成 132 张表的 DDL 与 Flyway V1–V7 批次脚本。
 * 纯 Node，无第三方依赖。生成结果只用于评审与本地空库验证，不直接落生产。
 *
 * 用法：node scripts/db/gen-ddl.mjs
 * 输出：db/flyway/<schema>/V*.sql、db/ddl/<schema>.sql、db/ddl/inventory.json、db/ddl/report.json
 */
import fs from 'node:fs';
import path from 'node:path';

const docPath = '开发文档-分层版/02-技术实现层/26-全量数据库设计与表结构.md';
const raw = fs.readFileSync(docPath, 'utf8');
const lines = raw.split(/\r?\n/);

const FLYWAY_VERSION_BY_BATCH = {
  1: '20261204100100',
  2: '20261204100200',
  3: '20261204100300',
  4: '20261204100400',
  5: '20261204100500',
  6: '20261204100600',
  7: '20261204100700'
};

const BATCH_NAME = {
  1: 'v1_base_identity',
  2: 'v2_channel_route',
  3: 'v3_merchant',
  4: 'v4_trade_reverse_notify',
  5: 'v5_settle_recon',
  6: 'v6_risk_open_saas_govern',
  7: 'v7_report'
};

const PARTITION = {
  pay_order: 'created_at',
  account_flow: 'created_at',
  recon_detail: 'settle_date',
  api_log: 'requested_at',
  rpt_trade_daily: 'stat_date'
};

const RENAMED_VERSION = {
  sp_contract: 'contract_version',
  profit_rule: 'rule_version'
};

const warnings = [];

function identifier(value) {
  return /^[a-z][a-z0-9_]*$/i.test(value);
}

function clean(value) {
  return String(value ?? '').replace(/`/g, '').replace(/\s+/g, ' ').trim();
}

function sqlString(value) {
  return String(value).replace(/\\/g, '\\\\').replace(/'/g, "''");
}

function truncate(value, max) {
  return value.length > max ? value.slice(0, max - 1) + '…' : value;
}

// ---------- 1. 表清单（库 / 类） ----------
const inventory = new Map();
for (const line of lines) {
  const match = /^\|\s*(\d+)\s*\|\s*`([^`]+)`\s*\|\s*([^|]+?)\s*\|\s*([A-F])\s*\|/.exec(line);
  if (match) {
    inventory.set(match[2], {
      listNo: Number(match[1]),
      table: match[2],
      schema: match[3].trim(),
      tableClass: match[4]
    });
  }
}
if (inventory.size !== 132) {
  throw new Error(`inventory expected 132, got ${inventory.size}`);
}

// ---------- 2. 章节切分 ----------
const sections = [];
for (let i = 0; i < lines.length; i++) {
  const heading = /^### (T-\d+A?) `([^`]+)`（([^）]*)）/.exec(lines[i]);
  if (!heading) continue;
  let end = lines.length;
  for (let j = i + 1; j < lines.length; j++) {
    if (/^### T-/.test(lines[j]) || /^## [0-9]/.test(lines[j])) {
      end = j;
      break;
    }
  }
  const body = lines.slice(i + 1, end);
  const responsibilityLine = body.find((l) => l.startsWith('职责：'));
  sections.push({
    tId: heading[1],
    table: heading[2],
    schemaClass: heading[3],
    body,
    comment: responsibilityLine ? clean(responsibilityLine.replace(/^职责：/, '')) : heading[2]
  });
}
if (sections.length !== 132) {
  throw new Error(`sections expected 132, got ${sections.length}`);
}

// ---------- 3. 字段解析 ----------
function parseFieldRows(bodyLines) {
  const fields = [];
  for (const line of bodyLines) {
    if (!line.startsWith('|')) continue;
    const cells = line.split('|').slice(1, -1).map((c) => c.trim());
    if (cells.length < 4) continue;
    const first = clean(cells[0]);
    if (!first || first === '字段' || first === '列' || /^-+$/.test(first)) continue;
    if (/[\u4e00-\u9fa5]/.test(first)) continue;

    let typeCell;
    let nullCell;
    let defaultCell = '';
    let descCell;
    if (cells.length === 5) {
      typeCell = cells[1];
      nullCell = cells[2];
      defaultCell = cells[3];
      descCell = cells[4];
    } else if (cells.length === 4) {
      typeCell = cells[1];
      nullCell = cells[2];
      descCell = cells[3];
    } else {
      continue;
    }

    const names = first.split(/\s*\/\s*/).map(clean).filter(Boolean);
    let types = clean(typeCell).split(/\s*\/\s*/).filter(Boolean);
    let nulls = clean(nullCell).split(/\s*\/\s*/).filter(Boolean);
    if (types.length === 1) types = names.map(() => types[0]);
    if (nulls.length === 1) nulls = names.map(() => nulls[0]);
    if (types.length !== names.length || nulls.length !== names.length) {
      warnings.push(`字段行拆分失败: ${line}`);
      continue;
    }
    names.forEach((name, index) => {
      if (!identifier(name)) {
        warnings.push(`非法字段名 ${name}: ${line}`);
        return;
      }
      const nullable = nulls[index] === '是';
      fields.push({
        name,
        type: types[index],
        nullable,
        default: normalizeDefault(defaultCell),
        comment: truncate(clean(descCell), 500)
      });
    });
  }
  return fields;
}

function normalizeDefault(value) {
  const text = clean(value);
  if (!text || text === '—' || text === '-') return { kind: 'none' };
  if (/^null$/i.test(text)) return { kind: 'sql', value: 'NULL' };
  if (/^current_timestamp(\(\d\))?$/i.test(text)) return { kind: 'sql', value: text.toUpperCase() };
  if (/^-?\d+(\.\d+)?$/.test(text)) return { kind: 'sql', value: text };
  const original = String(value).trim();
  const backticked = /^`([^`]+)`$/.exec(original);
  const rawValue = backticked ? backticked[1] : text;
  return { kind: 'literal', value: rawValue };
}

// §4.2/4.3/4.4 的示例字段表
function subSectionFields(startHeading, endHeading) {
  const start = lines.findIndex((l) => l.startsWith(startHeading));
  const end = lines.findIndex((l, i) => i > start && l.startsWith(endHeading));
  if (start < 0 || end < 0) throw new Error(`missing subsection ${startHeading}`);
  return parseFieldRows(lines.slice(start + 1, end));
}
const examplePayOrder = subSectionFields('### 4.2 ', '### 4.3 ');
const exampleBalance = subSectionFields('### 4.3 ', '### 4.4 ');
const exampleReconDiff = subSectionFields('### 4.4 ', '## 5. ');

function subSectionLines(startHeading, endHeading) {
  const start = lines.findIndex((l) => l.startsWith(startHeading));
  const end = lines.findIndex((l, i) => i > start && l.startsWith(endHeading));
  if (start < 0 || end < 0) throw new Error(`missing subsection ${startHeading}`);
  return lines.slice(start + 1, end);
}
const exampleLines = {
  pay_order: subSectionLines('### 4.2 ', '### 4.3 '),
  account_balance: subSectionLines('### 4.3 ', '### 4.4 '),
  recon_diff: subSectionLines('### 4.4 ', '## 5. ')
};

// ---------- 4. 约束解析 ----------
function parseKeys(bodyLines, columns) {
  const unique = [];
  const indexes = [];
  for (const line of bodyLines) {
    const trimmed = line.trim();
    if (trimmed.startsWith('|')) continue;
    if (!/^(唯一键|索引)/.test(trimmed)) continue;
    let mode = null;
    for (const segment of trimmed.split(/[；;]/)) {
      if (/^唯一键/.test(segment.trim())) mode = 'unique';
      else if (/^索引/.test(segment.trim())) mode = 'index';
      if (!mode) continue;
      const groups = [...segment.matchAll(/`([^`]+)`/g)].map((m) => m[1]);
      const candidates = groups.length ? groups : [...segment.matchAll(/(\([^)]*\))/g)].map((m) => m[1]);
      for (const candidate of candidates) {
        const text = clean(candidate).replace(/^\(/, '').replace(/\)$/, '');
        if (!text || /[\u4e00-\u9fa5]/.test(text)) continue;
        if (!/[(),]/.test(text) && !columns.has(text)) continue;
        const cols = text.split(',').map((c) => clean(c).replace(/\(\d+\)$/, '')).filter(Boolean);
        if (!cols.length || !cols.every(identifier)) continue;
        const target = mode === 'unique' ? unique : indexes;
        if (!target.some((key) => key.join(',') === cols.join(','))) target.push(cols);
      }
    }
  }
  return { unique, indexes };
}

// ---------- 5. 组装字段 ----------
function genericColumns(tableClass, existingNames, partitionColumn) {
  const result = [];
  if (!existingNames.has('id')) {
    result.push({ name: 'id', type: 'BIGINT UNSIGNED', nullable: false, default: { kind: 'none' }, comment: '主键', autoIncrement: true });
  }
  const needsTenant = tableClass === 'A' && !existingNames.has('tenant_id');
  const needsOwner = tableClass === 'E' && !existingNames.has('owner_tenant_id') && !existingNames.has('tenant_id');
  if (needsTenant) {
    result.push({ name: 'tenant_id', type: 'VARCHAR(32)', nullable: false, default: { kind: 'literal', value: '0' }, comment: '归属租户' });
  }
  if (needsOwner) {
    result.push({ name: 'owner_tenant_id', type: 'VARCHAR(32)', nullable: false, default: { kind: 'literal', value: '0' }, comment: '归属服务商' });
  }
  const hasBusinessVersion = existingNames.has('version');
  if (!hasBusinessVersion) {
    result.push({ name: 'version', type: 'INT', nullable: false, default: { kind: 'sql', value: '0' }, comment: '乐观锁' });
  }
  if (!existingNames.has('created_at')) {
    result.push({ name: 'created_at', type: 'DATETIME(3)', nullable: false, default: { kind: 'sql', value: 'CURRENT_TIMESTAMP(3)' }, comment: '创建时间 UTC' });
  }
  if (!existingNames.has('updated_at')) {
    result.push({ name: 'updated_at', type: 'DATETIME(3)', nullable: false, default: { kind: 'sql', value: 'CURRENT_TIMESTAMP(3)' }, comment: '更新时间 UTC', onUpdate: true });
  }
  if (!existingNames.has('created_by')) {
    result.push({ name: 'created_by', type: 'VARCHAR(64)', nullable: false, default: { kind: 'literal', value: 'system' }, comment: '创建人' });
  }
  if (!existingNames.has('updated_by')) {
    result.push({ name: 'updated_by', type: 'VARCHAR(64)', nullable: true, default: { kind: 'none' }, comment: '最后修改人' });
  }
  if (!existingNames.has('trace_id')) {
    result.push({ name: 'trace_id', type: 'VARCHAR(64)', nullable: true, default: { kind: 'none' }, comment: '链路追踪' });
  }
  if (partitionColumn && !existingNames.has(partitionColumn) && !result.some((f) => f.name === partitionColumn)) {
    result.push({ name: partitionColumn, type: 'DATE', nullable: false, default: { kind: 'none' }, comment: '分区键' });
  }
  return result;
}

function buildTable(section) {
  const inv = inventory.get(section.table);
  if (!inv) throw new Error(`inventory missing ${section.table}`);
  const headingParts = section.schemaClass.split(/\s+\/\s+/);
  const schemaPart = headingParts[0] || inv.schema;
  const classPart = headingParts[1] || inv.tableClass;
  const tableClass = classPart.replace(/[，,].*/, '').trim();
  const schemaMap = { P: 'platform', T: 'tenant', S: 'summary', A: 'archive', X: 'sandbox' };
  const schemas = schemaPart.split('/').map((s) => schemaMap[s.trim()] || s.trim());

  let business = parseFieldRows(section.body);
  if (section.table === 'pay_order') business = [...examplePayOrder, ...business];
  if (section.table === 'account_balance') business = [...exampleBalance, ...business];
  if (section.table === 'recon_diff') business = [...exampleReconDiff, ...business];

  // 去重（后者覆盖前者默认值，但保留首次顺序）
  const byName = new Map();
  for (const field of business) {
    if (byName.has(field.name)) {
      byName.set(field.name, { ...byName.get(field.name), ...field });
    } else {
      byName.set(field.name, field);
    }
  }
  let fields = [...byName.values()];

  // P0-5：业务版本列改名
  if (RENAMED_VERSION[section.table]) {
    const replacement = RENAMED_VERSION[section.table];
    fields = fields.map((f) => (f.name === 'version' ? { ...f, name: replacement, comment: '业务版本（与乐观锁 version 分离）' } : f));
  }

  // P0-4：补 status 列（索引已引用）
  if (section.table === 'chargeback_case' && !fields.some((f) => f.name === 'status')) {
    fields.push({ name: 'status', type: 'VARCHAR(16)', nullable: false, default: { kind: 'literal', value: 'OPEN' }, comment: '案件状态' });
    warnings.push('P0-4 chargeback_case：补 status 列以满足 (tenant_id,status,created_at) 索引');
  }
  if (section.table === 'purge_progress' && !fields.some((f) => f.name === 'status')) {
    fields.push({ name: 'status', type: 'VARCHAR(16)', nullable: false, default: { kind: 'literal', value: 'PENDING' }, comment: '清退步骤状态' });
    warnings.push('P0-4 purge_progress：补 status 列以满足 (tenant_id,status) 索引');
  }

  // P1：recon_diff.owner 允许空（C6 空值阻断）
  if (section.table === 'recon_diff') {
    fields = fields.map((f) => (f.name === 'owner' ? { ...f, nullable: true, default: { kind: 'sql', value: 'NULL' } } : f));
    warnings.push('26 P1 recon_diff.owner 改为可空');
  }

  // P1：sms_code 补 tenant_id
  if (section.table === 'sms_code' && !fields.some((f) => f.name === 'tenant_id')) {
    fields.push({ name: 'tenant_id', type: 'VARCHAR(32)', nullable: false, default: { kind: 'literal', value: '0' }, comment: '归属租户' });
    warnings.push('26 P1 sms_code 补 tenant_id');
  }

  // P1：settlement_account 补盲索引载体
  if (section.table === 'settlement_account' && !fields.some((f) => f.name === 'account_no_hash')) {
    fields.push({ name: 'account_no_hash', type: 'CHAR(64)', nullable: true, default: { kind: 'none' }, comment: '账号哈希（盲索引）' });
    warnings.push('26 P1 settlement_account 补 account_no_hash 盲索引载体');
  }

  const partitionColumn = PARTITION[section.table];
  if (partitionColumn && partitionColumn !== 'created_at' && !fields.some((f) => f.name === partitionColumn)) {
    fields.push({ name: partitionColumn, type: 'DATE', nullable: false, default: { kind: 'none' }, comment: '分区键' });
    warnings.push(`P0-3 ${section.table} 补分区列 ${partitionColumn}`);
  }

  const existingNames = new Set(fields.map((f) => f.name));
  const generic = genericColumns(tableClass, existingNames, partitionColumn);
  const allFields = [];
  const seen = new Set();
  for (const field of [...generic, ...fields]) {
    if (seen.has(field.name)) continue;
    seen.add(field.name);
    allFields.push(field);
  }
  // id 必须在第一位
  allFields.sort((a, b) => (a.name === 'id' ? -1 : b.name === 'id' ? 1 : 0));

  // 约束
  const columnSet = new Set(allFields.map((f) => f.name));
  let { unique, indexes } = parseKeys(section.body, columnSet);
  if (RENAMED_VERSION[section.table]) {
    const replacement = RENAMED_VERSION[section.table];
    const rename = (keys) => keys.map((key) => key.map((c) => (c === 'version' ? replacement : c)));
    unique = rename(unique);
    indexes = rename(indexes);
  }
  if (exampleLines[section.table]) {
    const exampleKeys = parseKeys(exampleLines[section.table], columnSet);
    unique = [...exampleKeys.unique, ...unique];
    indexes = [...exampleKeys.indexes, ...indexes];
  }
  // P1 关键唯一键修正
  if (section.table === 'sms_code') {
    unique = unique.filter((k) => !k.includes('mobile_hash') || k.includes('tenant_id'));
    if (!unique.some((k) => k.join(',') === 'tenant_id,mobile_hash,scene,created_at')) {
      unique.push(['tenant_id', 'mobile_hash', 'scene', 'created_at']);
    }
  }
  if (section.table === 'webhook_delivery') {
    unique.push(['tenant_id', 'delivery_no']);
    warnings.push('26 P1 webhook_delivery 补 (tenant_id, delivery_no) 唯一键');
  }
  if (section.table === 'settlement_account') {
    indexes.push(['tenant_id', 'account_no_hash']);
  }
  if (section.table === 'recon_detail') {
    unique.push(['tenant_id', 'settle_date', 'detail_no']);
    warnings.push('P0-3 recon_detail 补唯一键 (tenant_id, settle_date, detail_no)');
  }
  if (section.table === 'pay_order') {
    unique.push(['pay_no', 'created_at']);
    unique.push(['channel_code', 'channel_order_no', 'created_at']);
  }
  if (section.table === 'account_flow') {
    unique.push(['tenant_id', 'flow_no', 'created_at']);
  }

  const columnNames = new Set(allFields.map((f) => f.name));
  const normalizeKeys = (keys, isUnique) => {
    const seenKeys = new Set();
    const result = [];
    for (const original of keys) {
      let cols = original.filter((c) => columnNames.has(c));
      if (cols.length !== original.length) {
        warnings.push(`${section.table}: 索引/唯一键含不存在的列 ${original.join(',')}，已过滤`);
      }
      if (isUnique && partitionColumn && !cols.includes(partitionColumn) && columnNames.has(partitionColumn)) {
        cols = [...cols, partitionColumn];
      }
      if (!cols.length) continue;
      const signature = cols.join(',');
      if (seenKeys.has(signature)) continue;
      seenKeys.add(signature);
      result.push(cols);
    }
    return result;
  };
  unique = normalizeKeys(unique, true);
  indexes = normalizeKeys(indexes, false);
  // 去掉与主键相同的唯一键
  unique = unique.filter((k) => !(k.length === 1 && k[0] === 'id'));
  if (indexes.length > 5) {
    warnings.push(`${section.table}: 索引数 ${indexes.length} > 5，需 P1 收敛评审`);
  }

  return {
    tId: section.tId,
    table: section.table,
    schemas,
    tableClass,
    fields: allFields,
    unique,
    indexes,
    partitionColumn,
    comment: truncate(section.comment, 200),
    batch: batchOf(section.tId)
  };
}

function batchOf(tId) {
  if (tId === 'T-21A') return 1;
  const n = Number(tId.slice(2));
  if (n <= 21) return 1;
  if ((n >= 22 && n <= 35) || n === 37) return 2;
  if ((n >= 67 && n <= 83) || (n >= 122 && n <= 125) || n === 128) return 3;
  if (n === 36 || (n >= 38 && n <= 46) || n === 93 || n === 94) return 4;
  if (n >= 47 && n <= 66) return 5;
  if ((n >= 84 && n <= 116 && n !== 93 && n !== 94) || n === 126 || n === 127 || (n >= 129 && n <= 131)) return 6;
  if (n >= 117 && n <= 121) return 7;
  throw new Error(`no batch for ${tId}`);
}

// ---------- 6. 生成 SQL ----------
function renderDefault(field) {
  if (!field.default || field.default.kind === 'none') return '';
  if (field.default.kind === 'sql') return ` DEFAULT ${field.default.value}`;
  return ` DEFAULT '${sqlString(field.default.value)}'`;
}

function renderColumn(field) {
  const pieces = [`  \`${field.name}\` ${field.type}`];
  pieces.push(field.nullable ? 'NULL' : 'NOT NULL');
  if (field.autoIncrement) pieces.push('AUTO_INCREMENT');
  const defaultValue = renderDefault(field);
  if (defaultValue) pieces.push(defaultValue.trim());
  if (field.onUpdate) pieces.push('ON UPDATE CURRENT_TIMESTAMP(3)');
  pieces.push(`COMMENT '${sqlString(field.comment || field.name)}'`);
  return pieces.join(' ');
}

function renderTable(table) {
  const body = [];
  body.push(`CREATE TABLE \`${table.table}\` (`);
  body.push(table.fields.map(renderColumn).join(',\n'));
  const pk = table.partitionColumn ? `  PRIMARY KEY (\`id\`,\`${table.partitionColumn}\`)` : '  PRIMARY KEY (`id`)';
  const definitions = [pk];
  table.unique.forEach((cols, index) => {
    definitions.push(`  UNIQUE KEY \`uk_${index + 1}\` (${cols.map((c) => `\`${c}\``).join(',')})`);
  });
  table.indexes.forEach((cols, index) => {
    definitions.push(`  KEY \`idx_${index + 1}\` (${cols.map((c) => `\`${c}\``).join(',')})`);
  });
  body[body.length - 1] += ',\n' + definitions.join(',\n');
  body.push(`) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='${sqlString(table.comment)}'`);
  if (table.partitionColumn) {
    body[body.length - 1] += `\nPARTITION BY RANGE COLUMNS(\`${table.partitionColumn}\`) (`;
    body.push(`  PARTITION p202612 VALUES LESS THAN ('2027-01-01'),`);
    body.push('  PARTITION pmax VALUES LESS THAN (MAXVALUE)');
    body.push(');');
  } else {
    body[body.length - 1] += ';';
  }
  return body.join('\n');
}

// ---------- 7. 输出 ----------
const tables = sections.map(buildTable);
const tablesBySchema = new Map();
for (const schema of ['platform', 'tenant', 'summary', 'archive', 'sandbox']) {
  tablesBySchema.set(schema, []);
}
for (const table of tables) {
  for (const schema of table.schemas) {
    if (!tablesBySchema.has(schema)) throw new Error(`unknown schema ${schema} for ${table.table}`);
    tablesBySchema.get(schema).push(table);
  }
}

fs.rmSync('db/flyway', { recursive: true, force: true });
fs.rmSync('db/ddl', { recursive: true, force: true });
fs.mkdirSync('db/ddl', { recursive: true });

const inventoryOut = [];
const report = {
  generatedAt: new Date().toISOString(),
  logicalTables: tables.length,
  physicalTables: {},
  batches: {},
  p0Fixes: [],
  warnings
};

for (const [schema, schemaTables] of tablesBySchema) {
  fs.mkdirSync(path.join('db/flyway', schema), { recursive: true });
  const byBatch = new Map();
  for (const table of schemaTables) {
    if (!byBatch.has(table.batch)) byBatch.set(table.batch, []);
    byBatch.get(table.batch).push(table);
  }
  const consolidated = [];
  for (const batch of [...byBatch.keys()].sort((a, b) => a - b)) {
    const batchTables = byBatch.get(batch).sort((a, b) => a.tId.localeCompare(b.tId, 'en', { numeric: true }));
    const sql = batchTables.map(renderTable).join('\n\n') + '\n';
    const fileName = `V${FLYWAY_VERSION_BY_BATCH[batch]}__${BATCH_NAME[batch]}.sql`;
    fs.writeFileSync(path.join('db/flyway', schema, fileName), sql);
    consolidated.push(`-- ${schema} / V${batch} ${BATCH_NAME[batch]} (${batchTables.length} tables)\n\n${sql}`);
    report.batches[`${schema}:V${batch}`] = batchTables.map((t) => t.table);
  }
  if (!byBatch.size) {
    const fileName = `V${FLYWAY_VERSION_BY_BATCH[1]}__v1_baseline_placeholder.sql`;
    fs.writeFileSync(path.join('db/flyway', schema, fileName), `-- ${schema} 基线占位：本期无表\nSELECT 1;\n`);
  }
  fs.writeFileSync(path.join('db/ddl', `${schema}.sql`), consolidated.join('\n'));
  report.physicalTables[schema] = schemaTables.length;
}

for (const table of tables) {
  inventoryOut.push({
    tId: table.tId,
    table: table.table,
    schemas: table.schemas,
    tableClass: table.tableClass,
    batch: table.batch,
    columns: table.fields.length,
    uniqueKeys: table.unique.length,
    indexes: table.indexes.length,
    partitionBy: table.partitionColumn || null
  });
}
fs.writeFileSync('db/ddl/inventory.json', JSON.stringify(inventoryOut, null, 2) + '\n');
fs.writeFileSync('db/ddl/report.json', JSON.stringify(report, null, 2) + '\n');

console.log(JSON.stringify({
  logicalTables: tables.length,
  physicalTables: report.physicalTables,
  batchTotals: Object.fromEntries(Object.entries(report.batches).map(([k, v]) => [k, v.length])),
  warnings: warnings.length
}, null, 2));
