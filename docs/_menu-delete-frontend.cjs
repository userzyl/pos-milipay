const fs=require('fs');
function rw(file, fn){const p='pay-web/'+file;let raw=fs.readFileSync(p,'utf8');const crlf=raw.includes('\r\n');let t=crlf?raw.replace(/\r\n/g,'\n'):raw;t=fn(t);fs.writeFileSync(p,crlf?t.replace(/\n/g,'\r\n'):t);}
// permissions fixture
rw('apps/op/src/api/fixtures/routes.ts', t=>{
  if(!t.includes("'sys.menu.delete'")) t=t.replace("  'sys.menu.create',", "  'sys.menu.create',\n  'sys.menu.delete',");
  return t;
});
// fixtures/menus.ts
rw('apps/op/src/api/fixtures/menus.ts', t=>{
  t=t.replace('  builtin: boolean\n  children: FixtureMenu[]', '  builtin: boolean\n  created_at: string\n  children: FixtureMenu[]');
  t=t.replace("    builtin: false,\n    children: [],", "    builtin: false,\n    created_at: '2026-12-01 10:00:00',\n    children: [],");
  if(!t.includes('/v1/admin/govern/menus/delete')){
    t=t.replace("  {\n    method: 'POST',\n    path: '/v1/admin/govern/roles/{roleCode}/menus',\n    handler: (request) => {\n      const roleCode = request.pathParams['roleCode'] ?? ''\n      const body = request.body as { menu_codes?: string[] } | null", `  {
    method: 'POST',
    path: '/v1/admin/govern/menus/delete',
    handler: (request) => {
      const body = request.body as { menu_code?: string; end?: string } | null
      if (!body?.menu_code) return rejected('菜单编码必填')
      const list = STORE[body.end ?? 'op'] ?? STORE.op ?? []
      const target = findNode(list, body.menu_code)
      if (!target) return notFound('菜单不存在')
      if (target.children.length > 0) return rejected('存在子菜单，请先删除子菜单')
      removeNode(list, body.menu_code)
      for (const [role, codes] of ROLE_GRANTS.entries()) {
        ROLE_GRANTS.set(role, codes.filter((code) => code !== body.menu_code))
      }
      return ok({ menu_code: body.menu_code, deleted: true })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/roles/{roleCode}/menus',
    handler: (request) => {
      const roleCode = request.pathParams['roleCode'] ?? ''
      const body = request.body as { menu_codes?: string[] } | null`);
  }
  return t;
});
// DictsView: move inline entry form to modal
rw('apps/op/src/views/govern/DictsView.vue', t=>{
  const startMarker='        <form v-if="entryFormOpen && canWrite" class="dict-entry-form" @submit.prevent="saveEntry">';
  const si=t.indexOf(startMarker);
  if(si<0){console.log('MISS dict entry inline');return t;}
  const ei=t.indexOf('        </form>', si)+'        </form>'.length;
  const block=t.slice(si,ei);
  const fields=block
    .replace('        <form v-if="entryFormOpen && canWrite" class="dict-entry-form" @submit.prevent="saveEntry">\n','')
    .replace(/\n        <\/form>$/,'')
    .split('\n').map(l=>l.startsWith('  ')?l.slice(2):l)
    .join('\n')
    .replace('class="dict-field dict-field--wide"','class="dict-field"');
  // remove inline block and trailing blank line
  t=t.slice(0,si)+t.slice(ei).replace(/^\n/,'');
  const modal=`\n    <!-- 字典数据新增 / 修改（统一弹窗） -->\n    <PayModal\n      :open="entryFormOpen && canWrite"\n      :title="entryEditing ? '修改字典数据' : '新增字典数据'\n      :subtitle="\`字典类型：\${activeType?.label ?? ''}\`"\n      width="lg"\n      @close="entryFormOpen = false"\n    >\n      <form class="dict-form" @submit.prevent="saveEntry">\n${fields}\n      </form>\n    </PayModal>\n`;
  const lastModal=t.lastIndexOf('    </PayModal>');
  const insertAt=lastModal+'    </PayModal>'.length;
  t=t.slice(0,insertAt)+'\n'+modal+t.slice(insertAt);
  return t;
});
console.log('frontend api/fixtures/dict patched');
