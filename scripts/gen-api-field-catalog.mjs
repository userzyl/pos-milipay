#!/usr/bin/env node
/**
 * 生成 docs/api/contract/12-api-field-catalog.md。
 *
 * 用途：P2-14 的“字段目录”基线。原清单 §1.7 的 345/388/428 无来源文件，
 * 本目录以 docs/openapi/openapi-v1.json（live 契约，六项门禁之一）为唯一输入，
 * 逐条枚举当前 paths / operations / schemas / 权限码，供后续对账与评审。
 *
 * 用法：node scripts/gen-api-field-catalog.mjs
 * 约束：只读 openapi-v1.json，只写 docs/api/contract/12-api-field-catalog.md。
 */
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const spec = JSON.parse(readFileSync(resolve(root, "docs/openapi/openapi-v1.json"), "utf8"));

const METHODS = ["get", "post", "put", "delete", "patch"];
const normalize = (v) => String(v ?? "").replace(/\|/g, "\\|").replace(/\s+/g, " ").trim();

const operations = [];
for (const path of Object.keys(spec.paths).sort()) {
  for (const method of METHODS) {
    const op = spec.paths[path][method];
    if (!op) continue;
    operations.push({
      path,
      method: method.toUpperCase(),
      operationId: op.operationId ?? "",
      permission: op["x-permission-code"] ?? "",
      scope: op["x-tenant-scope"] ?? "",
      idempotency: op["x-idempotency"] ?? "",
      audit: op["x-audit-action"] ?? "",
    });
  }
}

const schemas = Object.entries(spec.components?.schemas ?? {});
const realCodes = new Set(operations.map((o) => o.permission)
  .filter((p) => p && p !== "INTERNAL" && p !== "PUBLIC"));
const codeOps = new Map();
for (const op of operations) {
  if (!op.permission || op.permission === "INTERNAL" || op.permission === "PUBLIC") continue;
  if (!codeOps.has(op.permission)) codeOps.set(op.permission, []);
  codeOps.get(op.permission).push(`${op.method} ${op.path}`);
}

const typeOf = (schema) => {
  if (!schema) return "-";
  if (schema.$ref) return `ref:${schema.$ref.split("/").pop()}`;
  if (schema.type === "array") return `array<${typeOf(schema.items)}>`;
  if (schema.type === "object") {
    if (schema.additionalProperties) return "map";
    return "object";
  }
  if (Array.isArray(schema.enum)) {
    const values = schema.enum.slice(0, 8).join(", ");
    return `enum(${values}${schema.enum.length > 8 ? ", …" : ""})`;
  }
  return schema.type ? `${schema.type}${schema.format ? `(${schema.format})` : ""}` : "-";
};

const lines = [];
const push = (...parts) => lines.push(...parts);

push(
  "# API 字段目录（12-api-field-catalog）",
  "",
  `> 生成时间：${new Date().toISOString().slice(0, 10)}；生成脚本：\`scripts/gen-api-field-catalog.mjs\`。`,
  "> 唯一输入：`docs/openapi/openapi-v1.json`（live 契约，经 verify-openapi-snapshot 门禁）。",
  "> 口径：本文件是 P2-14 的字段级目录，按 live 契约逐条枚举；不代表 345/388/428 原始基线——",
  "> 该三个数字来自清单 §1.7 的聚合口径，其可枚举来源 `12-api-field-catalog.md` 此前不存在，",
  "> 无法按原文件逐条对账。校准结论与批次见 `docs/openapi/p2-14-b6-enumerable-gap.md`。",
  "",
  "## 1. 计数",
  "",
  "| 维度 | 数量 | 说明 |",
  "|---|---:|---|",
  `| paths | ${Object.keys(spec.paths).length} | OpenAPI \`paths\` 去重路径 |`,
  `| operations | ${operations.length} | 方法级操作（get/post） |`,
  `| schemas | ${schemas.length} | \`components.schemas\` |`,
  `| 权限码（真实） | ${realCodes.size} | 排除 INTERNAL/PUBLIC；与 permission-snapshot 门禁一致 |`,
  "",
  "### 与原清单聚合数的差异",
  "",
  "| 基线 | paths | operations | schemas |",
  "|---|---:|---:|---:|",
  "| 原清单 §1.7 | 345 | 388 | 428 |",
  `| 本目录（live） | ${Object.keys(spec.paths).length} | ${operations.length} | ${schemas.length} |`,
  `| 差 | ${Object.keys(spec.paths).length - 345} | ${operations.length - 388} | ${schemas.length - 428} |`,
  "",
  "> 差额无法逐条归因：原 345/388/428 的字段目录未入库，无法与 live 做逐条对账。",
  "> 本目录只对 live 契约负责；是否接受该基线见 `docs/openapi/p2-14-b6-enumerable-gap.md` §5 与 `docs/待确认问题清单.md` Q-36。",
  "",
  "## 2. 操作目录",
  "",
  "| # | Method | Path | operationId | 权限码 | 租户范围 | 幂等 | 审计动作 |",
  "|---:|---|---|---|---|---|---|---|",
);
operations.forEach((op, i) => {
  push(`| ${i + 1} | ${op.method} | \`${op.path}\` | ${normalize(op.operationId)} | \`${normalize(op.permission)}\` | ${normalize(op.scope)} | ${normalize(op.idempotency)} | ${normalize(op.audit)} |`);
});

push(
  "",
  "## 3. 权限码分布",
  "",
  "| 权限码 | 操作数 | 操作 |",
  "|---|---:|---|",
);
for (const code of [...codeOps.keys()].sort()) {
  const ops = codeOps.get(code);
  push(`| \`${code}\` | ${ops.length} | ${ops.map((o) => `\`${o}\``).join("<br>")} |`);
}

push(
  "",
  "## 4. Schema 字段目录",
  "",
  "> 类型列：`ref:<Name>` 引用、`array<…>` 数组、`object` 内嵌对象、`enum(…)` 枚举、`map` 字典、`integer(int64)` 等。",
  "",
);
for (const [name, schema] of [...schemas].sort(([a], [b]) => a.localeCompare(b))) {
  const required = new Set(schema.required ?? []);
  push(`### \`${name}\``, "");
  const props = Object.entries(schema.properties ?? {});
  if (props.length === 0) {
    push("_无字段_", "");
    continue;
  }
  push("| 字段 | 类型 | 必填 | 说明 |", "|---|---|---|---|");
  for (const [field, prop] of props) {
    push(`| \`${normalize(field)}\` | ${normalize(typeOf(prop))} | ${required.has(field) ? "是" : ""} | ${normalize(prop.description ?? "")} |`);
  }
  push("");
}

const outPath = resolve(root, "docs/api/contract/12-api-field-catalog.md");
mkdirSync(dirname(outPath), { recursive: true });
writeFileSync(outPath, lines.join("\n") + "\n", "utf8");
console.log(`written ${outPath}: paths=${Object.keys(spec.paths).length} ops=${operations.length} schemas=${schemas.length} codes=${realCodes.size}`);
