import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/capability', 4000)
  const r = await cdp.eval(`(() => {
    const el = document.querySelector('#app') || document.body;
    // 找所有 vue 实例，取其 setupState 中的 rows/loading/error
    const found = [];
    const walk = (vnode) => {};
    const root = el.__vue_app__?._instance;
    const collect = (inst, depth=0) => {
      if (!inst || depth > 20) return;
      const ss = inst.setupState || {};
      const keys = Object.keys(ss);
      const interesting = keys.filter(k=>/rows|channels|loading|error|status|selected/i.test(k));
      if (interesting.length) {
        found.push({ depth, comp: inst.type?.__name || inst.type?.name || '?',
          values: interesting.reduce((a,k)=>{ const v=ss[k]; a[k]= Array.isArray(v)? 'array['+v.length+']' : (typeof v==='object'&&v&&'value' in v? JSON.stringify(v.value).slice(0,80) : String(v).slice(0,80)); return a },{}) });
      }
      const sub = inst.subTree;
      const visit = (n) => { if(!n) return; if(n.component) collect(n.component, depth+1); if(Array.isArray(n.children)) n.children.forEach(visit); if(n.dynamicChildren) n.dynamicChildren.forEach(visit) };
      visit(sub);
    };
    if (root) collect(root);
    return found.slice(0,10);
  })()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
