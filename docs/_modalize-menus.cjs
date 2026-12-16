const fs=require('fs');
const p='pay-web/apps/op/src/views/govern/MenusPanel.vue';
let raw=fs.readFileSync(p,'utf8'); const crlf=raw.includes('\r\n'); let t=crlf?raw.replace(/\r\n/g,'\n'):raw;
if(!t.includes("import { PayModal } from '@pos-web/ui'")){
  t=t.replace("import { session } from '@/stores/instance'", "import { PayModal } from '@pos-web/ui'\nimport { session } from '@/stores/instance'");
}
t=t.replace("function startCreate(): void {", "function closeEditor(): void {\n  creating.value = false\n  selectedCode.value = ''\n}\n\nfunction startCreate(): void {");
t=t.replace("    creating.value = false\n    selectedCode.value = saved.menu_code\n    await loadTree()", "    creating.value = false\n    selectedCode.value = ''\n    await loadTree()");
const layoutStart=t.indexOf('    <div class="layout">');
const editorStart=t.indexOf('      <div class="editor">', layoutStart);
const matrixStart=t.indexOf('    <section class="matrix">', editorStart);
if(layoutStart<0||editorStart<0||matrixStart<0){console.log('MISS layout markers',layoutStart,editorStart,matrixStart);}
else {
  const treeHtml=t.slice(layoutStart, editorStart);
  const editorHtml=t.slice(editorStart, matrixStart);
  const formOpen='<form v-else class="form" @submit.prevent="submit">';
  const fi=editorHtml.indexOf(formOpen);
  const fe=editorHtml.indexOf('</form>', fi);
  let inner=editorHtml.slice(fi+formOpen.length, fe);
  inner=inner.replace(/\n\s*<h3>\{\{ creating \? '新建菜单' : '编辑菜单' \}\}<\/h3>/, '');
  inner=inner.replace('@click="creating = false; selectedCode = \'\'"', '@click="closeEditor"');
  const modal=`    <PayModal
      :open="creating || selected !== null"
      :title="creating ? '新建菜单' : '编辑菜单'"
      width="lg"
      @close="closeEditor"
    >
      <form class="form" @submit.prevent="submit">${inner}</form>
    </PayModal>\n\n`;
  t=t.slice(0,layoutStart)+treeHtml+'    </div>\n\n'+modal+t.slice(matrixStart);
}
t=t.replace(`.layout {
  display: grid;
  grid-template-columns: minmax(260px, 1fr) minmax(320px, 1.2fr);
  gap: 16px;
}`, `.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}`);
fs.writeFileSync(p, crlf?t.replace(/\n/g,'\r\n'):t);
console.log('MenusPanel patched');
