import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 3000)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 }).catch(()=>{})
  await cdp.eval('try { localStorage.clear() } catch(e){}')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.waitFor('document.querySelectorAll("input").length >= 3', { timeout: 12000 })
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval('(()=>{const x=[...document.querySelectorAll("button")].find(n=>n.innerText.includes("登录"));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()')
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  const r = await cdp.eval(`(async () => {
    const router = document.querySelector('#app').__vue_app__.config.globalProperties.$router;
    await router.push('/admin/govern/dicts');
    await new Promise(r=>setTimeout(r,1500));
    const m = document.querySelector('#pay-console-content');
    // 找左侧列表容器
    const list = m.querySelector('[class*=type-list], [class*=dict-type], aside, [class*=panel]');
    const leftItems = m.querySelectorAll('[class*=type-item], [class*=type] button').length;
    // 统计可见的字典类型条目（含滚动外的）
    const allTexts = [...m.querySelectorAll('button')].map(b=>b.innerText.trim()).filter(t=>t && /channel_|[a-z]+_[a-z]+/.test(t)).length;
    const scrollers = [...m.querySelectorAll('*')].filter(e => e.scrollHeight > e.clientHeight + 8).map(e => ({cls: String(e.className).slice(0,40), sh: e.scrollHeight, ch: e.clientHeight}));
    return { visibleTypeCount: leftItems, allTexts, scrollers: scrollers.slice(0,5), bodyScrollable: document.documentElement.scrollHeight > window.innerHeight };
  })()`)
  console.log(JSON.stringify(r, null, 1))
} finally { cdp.close() }
