const fs=require('fs');
function rw(file, pairs){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;for(const [a,b] of pairs){if(!t.includes(a)) console.log('MISS',file,a.slice(0,50)); else t=t.replace(a,b);}fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
rw('apps/op/src/views/channel/integration/IntegrationParamCard.vue',[
 ['      <IntegrationParamForm\n        :param="param"','      <IntegrationParamForm\n        v-if="param"\n        :param="param"']
]);
rw('apps/op/src/views/finance/ProfitsView.vue',[
 ['      <form class="form-grid" @submit.prevent="submitBill">\n      <label class="field">\n        <span>分润单</span>','      <form v-if="billTarget" class="form-grid" @submit.prevent="submitBill">\n      <label class="field">\n        <span>分润单</span>']
]);
rw('apps/op/src/views/govern/JobDefinitionsView.vue',[
 ['          <JobEditForm\n          :key="editing.job_code"','          <JobEditForm\n          v-if="editing"\n          :key="editing.job_code"']
]);
console.log('fixed narrow');
