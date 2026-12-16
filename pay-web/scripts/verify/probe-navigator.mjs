import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('about:blank', 200)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3000)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('about:blank', 150)
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2600)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  // 注入：拦截 router.push/replace 记录调用栈
  const r = await cdp.eval(`(async () => {
    const router = document.querySelector('#app').__vue_app__.config.globalProperties.$router;
    const calls = [];
    const origPush = router.push.bind(router);
    router.push = function(...args) { calls.push({type:'push', arg: JSON.stringify(args[0]), stack: new Error().stack.split('\\n').slice(2,5).join(' | ')}); return origPush(...args) };
    await new Promise(r=>setTimeout(r,50));
    router.push('/admin/channel/channels');
    await new Promise(r=>setTimeout(r,2500));
    return { final: location.pathname, calls: calls.slice(0,6) };
  })()`)
  console.log(JSON.stringify(r, null, 1).slice(0, 2000))
} finally { cdp.close() }
