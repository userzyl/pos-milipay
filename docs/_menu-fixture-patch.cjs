const fs=require('fs');
// routes.ts import and spread menu fixtures + add sys.menu permissions
const f='pay-web/apps/op/src/api/fixtures/routes.ts';
let t=fs.readFileSync(f,'utf8');
if(!t.includes("from './menus'")){
  t=t.replace("import { missingFixtureRoutes } from './missing'", "import { missingFixtureRoutes } from './missing'\nimport { menuFixtureRoutes } from './menus'");
}
if(!t.includes('...menuFixtureRoutes')){
  t=t.replace("export const opFixtureRoutes: readonly FixtureRoute[] = [\n", "export const opFixtureRoutes: readonly FixtureRoute[] = [\n  ...menuFixtureRoutes,\n");
  if(!t.includes('...menuFixtureRoutes')){
    t=t.replace("export const opFixtureRoutes: readonly FixtureRoute[] = [\r\n", "export const opFixtureRoutes: readonly FixtureRoute[] = [\r\n  ...menuFixtureRoutes,\r\n");
  }
}
if(!t.includes("'sys.menu.read'")){
  const marker="  'sys.user.read',";
  const i=t.indexOf(marker);
  if(i>=0){
    t=t.slice(0,i)+"  'sys.menu.read',\n  'sys.menu.create',\n  'sys.menu.edit',\n  'sys.menu.status',\n  'sys.menu.sort',\n  'sys.menu.roleread',\n  'sys.menu.grant',\n"+t.slice(i);
  } else console.log('no sys.user.read marker');
}
fs.writeFileSync(f,t);

// shared permission.ts add sys.menu.* near gov.menu.*
const pf='pay-web/packages/shared/src/permission.ts';
let p=fs.readFileSync(pf,'utf8');
if(!p.includes("'sys.menu.read'")){
  const marker="  'gov.menu.write',";
  const i=p.indexOf(marker);
  if(i>=0){
    const lineEnd=p.indexOf('\n',i);
    const insert="\n  'sys.menu.create',\n  'sys.menu.edit',\n  'sys.menu.grant',\n  'sys.menu.read',\n  'sys.menu.roleread',\n  'sys.menu.sort',\n  'sys.menu.status',";
    p=p.slice(0,lineEnd)+insert+p.slice(lineEnd);
  } else console.log('no gov.menu.write marker');
}
fs.writeFileSync(pf,p);
console.log('perm/fixture routes patched');
