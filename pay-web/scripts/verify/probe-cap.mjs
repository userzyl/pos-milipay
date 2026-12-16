import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/channel/capability', 4000)
  const r = await cdp.eval(`(async () => {
    // 直接打接口，看返回什么
    const res = await fetch('/v1/admin/channel/capabilities?channel_code=WXPAY', {credentials:'include'});
    const json = await res.json();
    const sel = document.querySelector('select');
    return { status: res.status, dataLen: Array.isArray(json.data)? json.data.length : null,
      code: json.code, msg: json.message,
      selectValue: sel ? sel.value : null,
      selectOptions: sel ? [...sel.options].map(o=>o.value+'/'+o.text).slice(0,5) : null,
      bodySnippet: document.body.innerText.slice(0,200).replace(/\\n/g,' | ') };
  })()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
