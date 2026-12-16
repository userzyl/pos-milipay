// P2-14 字段门禁：统计每个 operation 是否具备 4xx/5xx 响应与治理标注。
// 用法：node scripts/check-openapi-fields.mjs [docs/openapi/openapi-v1.json]
// 退出码：0 全部覆盖；1 存在缺口（当前用于报告，尚未接入 CI 阻断）。
import fs from 'node:fs';
const file = process.argv[2] || 'docs/openapi/openapi-v1.json';
const doc = JSON.parse(fs.readFileSync(file, 'utf8'));
const required = ['x-permission-code', 'x-idempotency', 'x-tenant-scope', 'x-audit-action'];
let total = 0, httpOk = 0, extOk = 0;
const missing = [];
for (const [path, item] of Object.entries(doc.paths || {})) {
  for (const [method, op] of Object.entries(item)) {
    if (!['get', 'post', 'put', 'patch', 'delete'].includes(method)) continue;
    total++;
    const codes = Object.keys(op.responses || {});
    const has4 = codes.some(c => c.startsWith('4'));
    const has5 = codes.some(c => c.startsWith('5'));
    if (has4 && has5) httpOk++;
    const lacks = required.filter(k => op[k] === undefined);
    if (lacks.length === 0) extOk++;
    else missing.push(`${method.toUpperCase()} ${path} missing ${lacks.join(',')}`);
  }
}
let semanticOk = true;
const dmRefund = doc.paths?.["/v1/dm/refunds"]?.post;
if (!dmRefund || dmRefund["x-idempotency"] !== "KEY") {
  missing.push("POST /v1/dm/refunds must use x-idempotency=KEY (outRefundNo)"); semanticOk = false;
}
const dmSubmit = doc.paths?.["/v1/dm/profile/submit"]?.post;
if (!dmRefund || dmRefund["x-audit-action"] !== "REFUND") {
  missing.push("POST /v1/dm/refunds must use x-audit-action=REFUND"); semanticOk = false;
}
if (!doc.paths?.["/v1/dm/home"]?.get || doc.paths["/v1/dm/home"].get["x-tenant-scope"] !== "DIRECT_MERCHANT") {
  missing.push("/v1/dm/* must use x-tenant-scope=DIRECT_MERCHANT"); semanticOk = false;
}
if (!dmSubmit || dmSubmit["x-audit-action"] !== "SUBMIT") {
  missing.push("POST /v1/dm/profile/submit must use x-audit-action=SUBMIT"); semanticOk = false;
}
console.log(`operations=${total} http4xx5xx=${httpOk} governanceExtensions=${extOk}`);
missing.slice(0, 30).forEach(m => console.log('MISSING', m));
process.exit(httpOk === total && extOk === total && semanticOk ? 0 : 1);
