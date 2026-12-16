import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2000)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('about:blank',150)
  await cdp.goto('http://127.0.0.1:5299/admin/channel/channels', 2600)
  // 点"新建渠道"打开抽屉，测其尺寸与是否有放大控件
  const btn = await cdp.eval(`(()=>{const b=[...document.querySelectorAll('button')].find(x=>/新建|创建/.test(x.innerText));if(!b)return null;const r=b.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2,text:b.innerText.trim()}})()`)
  console.log('触发按钮:', JSON.stringify(btn))
  if (btn) {
    await cdp.clickAt(btn.x, btn.y)
    await new Promise(r=>setTimeout(r,1400))
    const d = await cdp.eval(`(() => {
      const panel = document.querySelector('.pay-drawer__panel, [role=dialog], .form-drawer');
      if (!panel) return { noDialog: true };
      const cs = getComputedStyle(panel);
      const r = panel.getBoundingClientRect();
      // 找是否有放大/全屏/最大化控件
      const btns = [...panel.querySelectorAll('button')].map(b=>({t:b.innerText.trim().slice(0,8), aria:b.getAttribute('aria-label')||'', title:b.getAttribute('title')||''}));
      const hasZoom = btns.some(b=>/放大|全屏|最大|展开|fullscreen|maximize/i.test(b.t+b.aria+b.title)) ||
        !!panel.querySelector('[class*=maximize],[class*=fullscreen],[class*=expand]');
      return { width: Math.round(r.width), height: Math.round(r.height),
        maxWidth: cs.maxWidth, vw: window.innerWidth,
        ratio: Math.round(r.width/window.innerWidth*100),
        hasZoomControl: hasZoom, buttonCount: btns.length,
        sampleButtons: btns.slice(0,8) };
    })()`)
    console.log('抽屉:', JSON.stringify(d,null,1))
    await cdp.screenshot('docs/refactor-v7/shots/dlg-before.png')
  }
} finally { cdp.close() }
