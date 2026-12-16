const fs=require('fs');
function rep(file, pairs){
  let t=fs.readFileSync(file,'utf8'); let miss=[];
  for(const [a,b] of pairs){ if(!t.includes(a)) miss.push(a.slice(0,60)); else t=t.split(a).join(b); }
  fs.writeFileSync(file,t); if(miss.length) console.log('MISS', file, miss);
}
// 1) default pageSize 20 -> 10
rep('pay-web/packages/access/src/list-state.ts', [
  ["const pageSize = ref(options.pageSize ?? 20)", "const pageSize = ref(options.pageSize ?? 10)"]
]);
rep('pay-web/apps/mch/src/views/trade/RefundsView.vue', [["const pageSize = 20", "const pageSize = 10"]]);
rep('pay-web/apps/op/src/views/govern/UserOrgPanel.vue', [["const pageSize = ref(20)", "const pageSize = ref(10)"]]);
rep('pay-web/apps/op/src/views/govern/logs/LogCategoryView.vue', [["size: 20", "size: 10"]]);
// 2) PayDataTable
const f='pay-web/packages/ui/src/components/PayDataTable.vue';
rep(f, [
  ["    total: undefined,\n    page: 1,\n    pageSize: 20,", "    total: undefined,\n    page: 1,\n    pageSize: 10,"],
  ["const keyword = ref('')\nconst internalPage = ref(1)\nconst externalPaging = computed(() => props.total !== undefined)",
   "const keyword = ref('')\nconst internalPage = ref(1)\n/** 内置分页的每页条数（5–10），由页脚切换；默认跟随 prop（10）。 */\nconst internalPageSize = ref(props.pageSize)\nconst externalPaging = computed(() => props.total !== undefined)\nconst activePageSize = computed(() =>\n  externalPaging.value ? props.pageSize : internalPageSize.value\n)"],
  ["const pagedRows = computed<readonly unknown[]>(() => {\n  if (externalPaging.value) return filteredRows.value\n  const start = (internalPage.value - 1) * props.pageSize\n  return filteredRows.value.slice(start, start + props.pageSize)\n})\n\nconst showPager = computed(() => effectiveTotal.value > props.pageSize)",
   "const pagedRows = computed<readonly unknown[]>(() => {\n  if (externalPaging.value) return filteredRows.value\n  const start = (internalPage.value - 1) * activePageSize.value\n  return filteredRows.value.slice(start, start + activePageSize.value)\n})\n\n/** 分页条常显：即使只有 1 条也展示「共 N 条 / 5·10 条每页 / 上一页·下一页」。 */\nconst showPager = computed(() => true)"],
  ["watch(keyword, () => {\n  internalPage.value = 1\n})",
   "watch(keyword, () => {\n  internalPage.value = 1\n})\n\nwatch(\n  () => props.pageSize,\n  (next) => {\n    internalPageSize.value = next\n  }\n)"],
  ["  () => props.rows,\n  () => {\n    const maxPage = Math.max(1, Math.ceil(filteredRows.value.length / props.pageSize))\n    if (internalPage.value > maxPage) internalPage.value = maxPage\n  }",
   "  () => props.rows,\n  () => {\n    const maxPage = Math.max(1, Math.ceil(filteredRows.value.length / activePageSize.value))\n    if (internalPage.value > maxPage) internalPage.value = maxPage\n  }"],
  ["function onPageChange(nextPage: number, nextPageSize: number): void {\n  if (!externalPaging.value) {\n    internalPage.value = nextPage\n  }\n  emit('page-change', nextPage, nextPageSize)\n}",
   "function onPageChange(nextPage: number, nextPageSize: number): void {\n  const size = Math.min(10, Math.max(5, nextPageSize || activePageSize.value))\n  if (!externalPaging.value) {\n    internalPage.value = size === activePageSize.value ? nextPage : 1\n    internalPageSize.value = size\n  }\n  emit('page-change', nextPage, size)\n}"],
  ["      <PayTablePager\n        :total=\"effectiveTotal\"\n        :page=\"currentPage\"\n        :page-size=\"pageSize\"\n        :show-pager=\"showPager\"\n        @change=\"onPageChange($event, pageSize)\"\n      />",
   "      <PayTablePager\n        :total=\"effectiveTotal\"\n        :page=\"currentPage\"\n        :page-size=\"activePageSize\"\n        :show-pager=\"showPager\"\n        @change=\"onPageChange\"\n      />"]
]);
console.log('done');
