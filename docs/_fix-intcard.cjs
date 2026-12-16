const fs=require('fs');
const p='pay-web/apps/op/src/views/channel/integration/IntegrationParamCard.vue';
let t=fs.readFileSync(p,'utf8');
t=t.replace(':open="showForm && canWrite && param"', ':open="Boolean(showForm && canWrite && param)"');
fs.writeFileSync(p,t);
console.log('ok');
