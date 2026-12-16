import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2600)
  const n = await cdp.eval('document.querySelectorAll("input").length')
  if (n >= 3) {
    await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
    const b = await cdp.eval(`(() => { const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录')); if(!x) return null; const r=x.getBoundingClientRect(); return {x:r.x+r.width/2,y:r.y+r.height/2} })()`)
    if (b) await cdp.clickAt(b.x, b.y)
    await cdp.waitFor('!location.pathname.includes("login")', { timeout: 12000 })
    await new Promise((r) => setTimeout(r, 1500))
  }
  await cdp.goto('http://127.0.0.1:5299/admin/dm', 3000)
  await new Promise((r) => setTimeout(r, 2800))
  const info = await cdp.eval(`(() => {
    const tr = document.querySelector('#pay-console-content table tbody tr');
    const b = tr && [...tr.querySelectorAll('button')].find(x => x.innerText.trim() === '渠道配置');
    if (!b) return 'no-btn';
    const r = b.getBoundingClientRect();
    return JSON.stringify({ x: r.x + r.width / 2, y: r.y + r.height / 2 });
  })()`)
  if (info.startsWith('{')) { const p = JSON.parse(info); await cdp.clickAt(p.x, p.y); await new Promise((r)=>setTimeout(r,1500)) }

  // 改回调地址，填密钥，保存
  await cdp.eval(`(() => {
    const inputs = [...document.querySelectorAll('.dmcfg__field input')];
    const set = (el, v) => { el.value = v; el.dispatchEvent(new Event('input', { bubbles: true })) };
    // [0]=appid [1]=sub_appid [2]=api_key [3]=cert [4]=notify
    if (inputs[4]) set(inputs[4], 'https://pay.example.com/notify/v2/wxpay');
    if (inputs[2]) set(inputs[2], 'sk_live_testkey99887766');
  })()`)
  await new Promise((r) => setTimeout(r, 400))
  const saveBtn = await cdp.eval(`(() => {
    const b = [...document.querySelectorAll('.dmcfg__actions button')].find(x => x.innerText.includes('保存'));
    if (!b) return null;
    const r = b.getBoundingClientRect();
    return JSON.stringify({ x: r.x + r.width / 2, y: r.y + r.height / 2 });
  })()`)
  if (saveBtn) { const p = JSON.parse(saveBtn); await cdp.clickAt(p.x, p.y) }
  await new Promise((r) => setTimeout(r, 1600))
  console.log('modal closed:', await cdp.eval("!document.querySelector('[role=dialog]')"))
  console.log('notice:', await cdp.eval("(document.querySelector('.page__info, [role=status]') || {}).innerText || '-'"))
  console.log('errors:', (cdp.pageErrors ?? []).slice(-1).join('').slice(0, 200))
} finally { cdp.close() }
