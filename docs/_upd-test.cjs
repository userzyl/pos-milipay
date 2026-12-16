const fs=require('fs');
const f='pay-web/packages/ui/src/components/PayDataTable.test.ts';
let t=fs.readFileSync(f,'utf8');
t=t.replace(/props: \{ columns, rows: many, rowKey: 'pay_no', pageSize: 20 \}\n    \}\)\n    expect\(wrapper\.findAll\('tbody tr'\)\)\.toHaveLength\(20\)/, "props: { columns, rows: many, rowKey: 'pay_no', pageSize: 10 }\n    })\n    expect(wrapper.findAll('tbody tr')).toHaveLength(10)");
t=t.replace("expect(wrapper.text()).toContain('共 25 条')","expect(wrapper.text()).toContain('共 25 条')\n    expect(wrapper.text()).toContain('10 条/页')\n    expect(wrapper.text()).toContain('1 / 3')");
fs.writeFileSync(f,t);
console.log('test updated', t.includes("pageSize: 10 }") && t.includes("1 / 3"));
