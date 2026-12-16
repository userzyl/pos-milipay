const fs=require('fs');
// CSS
let css=fs.readFileSync('pay-web/packages/ui/src/components/PayDataTable.vue','utf8');
if(!css.includes('.pay-data-table__cell.is-index')){
  css=css.replace(".pay-data-table__toolbar {", ".pay-data-table__cell.is-index {\n  color: var(--ink-3);\n  font-variant-numeric: tabular-nums;\n}\n\n.pay-data-table__card-index {\n  display: inline-block;\n  margin-bottom: 4px;\n  color: var(--ink-4);\n  font-size: var(--text-caption);\n}\n\n.pay-data-table__toolbar {");
  fs.writeFileSync('pay-web/packages/ui/src/components/PayDataTable.vue', css);
}
// tests
let t=fs.readFileSync('pay-web/packages/ui/src/components/PayDataTable.test.ts','utf8');
t=t.replace("expect(headers).toEqual(['支付单号', '金额', '渠道', '适配器', '操作'])","expect(headers).toEqual(['序号', '支付单号', '金额', '渠道', '适配器', '操作'])");
t=t.replace("expect(headers).toEqual(['支付单号', '金额', '渠道', '操作'])","expect(headers).toEqual(['序号', '支付单号', '金额', '渠道', '操作'])");
t=t.replace("expect(headers).toEqual(['支付单号', '金额', '操作'])","expect(headers).toEqual(['序号', '支付单号', '金额', '操作'])");
fs.writeFileSync('pay-web/packages/ui/src/components/PayDataTable.test.ts', t);
console.log('ok', t.includes("'序号', '支付单号', '金额', '渠道', '适配器', '操作'"));
