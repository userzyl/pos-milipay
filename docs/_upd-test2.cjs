const fs=require('fs');
const f='pay-web/packages/ui/src/components/PayDataTable.test.ts';
let t=fs.readFileSync(f,'utf8');
t=t.replace("props: { columns, rows, rowKey: 'pay_no', total: 50, pageSize: 20 }\n    })\n    // 页脚已抽为 `PayTablePager`，类名随之改为 `footer__next`；行为不变。\n    await wrapper.find('button.footer__next').trigger('click')\n    expect(wrapper.emitted('page-change')?.[0]).toEqual([2, 20])", "props: { columns, rows, rowKey: 'pay_no', total: 50, pageSize: 10 }\n    })\n    // 页脚已抽为 `PayTablePager`，类名随之改为 `footer__next`；每页条数上限 10。\n    await wrapper.find('button.footer__next').trigger('click')\n    expect(wrapper.emitted('page-change')?.[0]).toEqual([2, 10])");
fs.writeFileSync(f,t);
console.log('ok', t.includes('toEqual([2, 10])'));
