import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/capability', 4000)
  // 找 panel 实例，调用它的 load，并同时读 document 里表格渲染
  const r = await cdp.eval(`(async () => {
    const root = document.querySelector('#app').__vue_app__?._instance;
    let panel = null;
    const visit = (inst) => {
      if (!inst || panel) return;
      if ((inst.type?.__name||'') === 'ChannelCapabilityPanel') { panel = inst; return }
      const walk = (n) => { if(!n||panel) return; if(n.component) visit(n.component); if(Array.isArray(n.children)) n.children.forEach(walk); if(n.dynamicChildren) n.dynamicChildren.forEach(walk) };
      walk(inst.subTree);
    };
    if (root) visit(root);
    if (!panel) return { noPanel: true };
    const ss = panel.setupState;
    const before = ss.rows?.length;
    await ss.load?.();
    await new Promise(r=>setTimeout(r,800));
    return { before, after: ss.rows?.length, err: ss.errorMessage, sample: ss.rows?.[0] ? JSON.stringify(ss.rows[0]).slice(0,200) : null };
  })()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
