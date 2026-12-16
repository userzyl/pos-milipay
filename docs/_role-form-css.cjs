const fs=require('fs');
for(const f of ['pay-web/apps/op/src/views/govern/RolesPanel.vue','pay-web/apps/op/src/views/govern/ActAsPanel.vue']){
  let t=fs.readFileSync(f,'utf8');
  const css='\n.role-form {\n  width: auto;\n  max-width: none;\n  max-height: none;\n  padding: 0;\n  overflow: visible;\n  background: transparent;\n}\n';
  const i=t.lastIndexOf('</style>');
  if(!t.includes('.role-form')) t=t.slice(0,i)+css+t.slice(i);
  fs.writeFileSync(f,t);
}
console.log('css ok');
