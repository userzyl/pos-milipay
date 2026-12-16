const fs=require('fs');
const p='pay-web/apps/op/src/views/govern/DictsView.interaction.test.ts';
let raw=fs.readFileSync(p,'utf8'); const crlf=raw.includes('\r\n'); let t=crlf?raw.replace(/\r\n/g,'\n'):raw;
t=t.split('.dict-entry-form').join('.pay-modal .dict-form');
fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);
console.log('dict test updated');
