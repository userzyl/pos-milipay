const fs=require('fs');
function rep(file, pairs){
  let t=fs.readFileSync(file,'utf8'); let miss=[];
  for(const [a,b] of pairs){ if(!t.includes(a)) miss.push(a.slice(0,50)); else t=t.split(a).join(b); }
  fs.writeFileSync(file,t); if(miss.length) console.log('MISS', file, miss);
}
rep('pay-modules/pay-govern/src/main/java/com/pay/milipay/govern/repository/model/SaasPlanPO.java', [
  ["public String featureJson;", "public String featureJson; public String menuCodes;"]
]);
rep('pay-modules/pay-govern/src/main/java/com/pay/milipay/govern/controller/dto/SaasPlanRequest.java', [
  ["Long price, String status) {", "Long price, String status, String menuCodes) {"],
  ["quotaSource, featureJson, slaLevel, supportLevel, price, status);", "quotaSource, featureJson, slaLevel, supportLevel, price, status, menuCodes);"]
]);
rep('pay-modules/pay-govern/src/main/java/com/pay/milipay/govern/controller/dto/SaasPlanVo.java', [
  ["    public String featureJson;", "    public String featureJson;\n    public String menuCodes;"],
  ["        v.featureJson = src.featureJson;", "        v.featureJson = src.featureJson;\n        v.menuCodes = src.menuCodes;"]
]);
rep('pay-modules/pay-govern/src/main/java/com/pay/milipay/govern/service/GovernQueryService.java', [
  ["String supportLevel, Long price, String status) {", "String supportLevel, Long price, String status, String menuCodes) {"]
]);
rep('pay-modules/pay-govern/src/main/java/com/pay/milipay/govern/service/impl/GovernQueryServiceImpl.java', [
  ["        plan.featureJson = command.featureJson();", "        plan.featureJson = command.featureJson();\n        plan.menuCodes = command.menuCodes();"],
  ["        existing.featureJson = plan.featureJson;", "        existing.featureJson = plan.featureJson;\n        existing.menuCodes = plan.menuCodes;"]
]);
// frontend API types
rep('pay-web/apps/op/src/api/saas.ts', [
  ["  readonly feature_json?: string | null", "  readonly feature_json?: string | null\n  readonly menu_codes?: string | null"]
]);
// fixture: pass menu_codes through plan save if echoed from body generically — inspect separately
console.log('done');
