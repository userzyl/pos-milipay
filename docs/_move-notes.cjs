const fs=require('fs');
function moveBlock(file, startMarker, endMarker){
  let t=fs.readFileSync(file,'utf8');
  const s=t.indexOf(startMarker);
  if(s<0){ console.log('NO START', file); return; }
  const e=t.indexOf(endMarker, s);
  if(e<0){ console.log('NO END', file); return; }
  const block=t.slice(s, e+endMarker.length);
  let rest=t.slice(0,s)+t.slice(e+endMarker.length);
  const tableIdx=rest.indexOf('<PayDataTable');
  if(tableIdx<0){ console.log('NO TABLE', file); return; }
  // line start of the table tag
  const lineStart=rest.lastIndexOf('\n', tableIdx)+1;
  const indent=rest.slice(lineStart, tableIdx);
  // reindent block to table's indentation
  const blockNorm=block.split(/\r?\n/).map((l,i)=> i===0 ? indent+l.trimStart() : l).join('\n');
  rest=rest.slice(0,lineStart)+blockNorm+'\n\n'+rest.slice(lineStart);
  fs.writeFileSync(file, rest);
  console.log('moved in', file, 'block len', block.length);
}
moveBlock('pay-web/apps/op/src/views/route/RouteDegradePanel.vue', '<section class="degrade-flow">', '</section>');
moveBlock('pay-web/apps/op/src/views/finance/SettlePayoutPanel.vue', '<p class="panel__note">', '</p>');
moveBlock('pay-web/apps/op/src/views/finance/SettleReconPanel.vue', '<p class="panel__note">', '</p>');
moveBlock('pay-web/apps/op/src/views/finance/SettleSplitPanel.vue', '<p class="panel__note">', '</p>');
moveBlock('pay-web/apps/op/src/views/govern/ApprovalsPanel.vue', '<p class="panel__legend">', '</p>');
