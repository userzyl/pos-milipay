const fs=require('fs');
function rep(file, pairs){
  let t=fs.readFileSync(file,'utf8'); let miss=[];
  for(const [a,b] of pairs){ if(!t.includes(a)) miss.push(a.slice(0,50)); else t=t.split(a).join(b); }
  fs.writeFileSync(file,t); if(miss.length) console.log('MISS', file, miss);
}
rep('pay-web/apps/mch/src/views/trade/RefundsView.vue', [
  ["const pageSize = 10\n", "const pageSize = ref(5)\n"],
  ["const start = (page.value - 1) * pageSize\n  return filteredRows.value.slice(start, start + pageSize)",
   "const start = (page.value - 1) * pageSize.value\n  return filteredRows.value.slice(start, start + pageSize.value)"],
  ["@page-change=\"(next: number) => (page = next)\"", "@page-change=\"onPagerChange\""],
  ["function onFilter(): void {\n  page.value = 1\n}",
   "function onFilter(): void {\n  page.value = 1\n}\n\nfunction onPagerChange(next: number, size: number): void {\n  pageSize.value = Math.min(10, Math.max(5, size || pageSize.value))\n  page.value = next\n}"]
]);
rep('pay-web/apps/op/src/views/channel/mapping/MappingTable.vue', [
  ["@page-change=\"emit('page-change', $event, pageSize)\"", "@page-change=\"onInnerPageChange\""],
  ["function flagsOf(row: MappingRow): readonly RowFlag[] {\n  return rowFlags(row, props.multi, props.ownerCounts)\n}",
   "function flagsOf(row: MappingRow): readonly RowFlag[] {\n  return rowFlags(row, props.multi, props.ownerCounts)\n}\n\nfunction onInnerPageChange(next: number, size: number): void {\n  emit('page-change', next, size)\n}"]
]);
rep('pay-web/apps/op/src/views/govern/UserOrgPanel.vue', [["const pageSize = ref(10)", "const pageSize = ref(5)"]]);
rep('pay-web/apps/op/src/views/govern/logs/LogCategoryView.vue', [["  size: 10", "  size: 5"], ["filters.size = 20", "filters.size = 5"]]);
rep('pay-web/apps/op/src/views/govern/logs/LogFilterBar.vue', [
  ["const sizeOptions = [20, 50, 100, 200] as const", "const sizeOptions = [5, 10] as const"],
  ["<option v-for=\"option in sizeOptions\" :key=\"option\" :value=\"option\">{{ option }}</option>",
   "<option v-for=\"option in sizeOptions\" :key=\"option\" :value=\"option\">{{ option }} 条/页</option>"]
]);
console.log('done');
