import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/capability', 4000)
  // 用页面内的 axios 实例（同源、带拦截器）——通过 window 上挂载的 app 拿不到，改用 XHR 拦截法：
  // 记录所有 XHR 请求与响应
  const r = await cdp.eval(`(async () => {
    const out = [];
    const origOpen = XMLHttpRequest.prototype.open;
    const origSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function(m,u){ this.__u=u; return origOpen.apply(this,arguments) };
    XMLHttpRequest.prototype.send = function(){
      this.addEventListener('load', ()=>{ out.push({u:this.__u, s:this.status, t:(this.responseText||'').slice(0,200)}) });
      return origSend.apply(this,arguments);
    };
    // 触发一次重新加载：改 select 再改回来
    const sel = document.querySelector('select');
    if (sel) { sel.value='ALIPAY'; sel.dispatchEvent(new Event('change',{bubbles:true})); }
    await new Promise(r=>setTimeout(r,1200));
    return out;
  })()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
