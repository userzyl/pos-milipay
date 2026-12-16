const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
function repairHeader(file, imports){
  rw(file,t=>{
    const start=t.indexOf('<script setup lang="ts">');
    const uiEnd=t.indexOf("} from '@pos-web/ui'", start);
    if(start<0||uiEnd<0){console.log('MISS repair',file);return t;}
    const end=uiEnd+"} from '@pos-web/ui'".length;
    return t.slice(0,start)+'<script setup lang="ts">\n'+imports.join('\n')+t.slice(end);
  });
}
repairHeader('apps/op/src/views/finance/SettleGuaranteePanel.vue', [
"import { computed, reactive, ref } from 'vue'",
"import { createIdempotencyKey, formatMoney } from '@pos-web/shared'",
"import { PayModal, PayStatStrip, type PayStatItem } from '@pos-web/ui'"
]);
repairHeader('apps/op/src/views/finance/SettleReconPanel.vue', [
"import { computed, onMounted, reactive, ref } from 'vue'",
"import { useList } from '@pos-web/access'",
"import { createIdempotencyKey, formatDateTime, formatMoney, displayValue } from '@pos-web/shared'",
"import {\n  DictText,\n  PayAmount,\n  PayDataTable,\n  PayModal,\n  PayStatStrip,\n  PayStatusTag,\n  type PayStatItem,\n  type PayTableColumn\n} from '@pos-web/ui'"
]);
repairHeader('apps/op/src/views/finance/SettleSplitPanel.vue', [
"import { computed, reactive, ref } from 'vue'",
"import { createIdempotencyKey } from '@pos-web/shared'",
"import { PayAmount, PayDataTable, PayModal, PayStatStrip, type PayStatItem, type PayTableColumn } from '@pos-web/ui'"
]);
repairHeader('apps/op/src/views/govern/ExportsView.vue', [
"import { computed, onMounted, reactive, ref } from 'vue'",
"import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'",
"import { PayModal, PayPageState, PayStatStrip, type PayStatItem } from '@pos-web/ui'"
]);
repairHeader('apps/op/src/views/govern/JobDefinitionsView.vue', [
"import { computed, onMounted, reactive, ref } from 'vue'",
"import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'",
"import { PayModal, PayPageState, PayStatStrip } from '@pos-web/ui'"
]);
rw('apps/op/src/views/route/RouteDegradePanel.vue', t=>t.replace('  PayStatusTag     PayModal\n', '  PayStatusTag,\n  PayModal\n'));
console.log('repaired');
