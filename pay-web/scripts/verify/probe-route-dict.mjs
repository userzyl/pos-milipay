import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3200)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch (e) {}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2600)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  const r = await cdp.eval(`(() => {
    const router = document.querySelector('#app').__vue_app__.config.globalProperties.$router;
    const all = router.getRoutes();
    const dicts = all.filter(x => x.path.includes('dicts') || x.path.includes('dict'));
    const govern = all.filter(x => x.path.startsWith('/admin/govern')).map(x=>({p:x.path, n:x.name}));
    const resolved = router.resolve('/admin/govern/dicts');
    return { dicts: dicts.map(x=>({p:x.path, n:x.name, c:x.components?.default?.name || String(x.components?.default)?.slice(0,60)})), resolved: {path: resolved.path, name: resolved.name, matched: resolved.matched.map(m=>m.path)}, governCount: govern.length };
  })()`)
  console.log(JSON.stringify(r, null, 1))
} finally { cdp.close() }
