import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  await cdp.typeInto('input','PLATFORM',{index:0})
  await cdp.typeInto('input','admin',{index:1})
  await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  await cdp.clickAt(b.x,b.y)
  await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  await cdp.goto('http://127.0.0.1:5299/admin/', 3000)
  const r = await cdp.eval(`(() => {
    const l1 = [...document.querySelectorAll('.pay-console__level1')].map(e => ({
      text: e.innerText.trim().replace(/\\s+/g,' '), tag: e.tagName,
      expanded: e.getAttribute('aria-expanded'), href: e.getAttribute('href'), active: e.className.includes('is-active')
    }));
    const groups = [...document.querySelectorAll('.menu-node__group')].map(e => e.innerText.trim().replace(/\\s+/g,' '));
    const leaves = [...document.querySelectorAll('.menu-node__leaf')].map(e => ({t:e.innerText.trim(), href:e.getAttribute('href')}));
    const d2 = document.querySelectorAll('.menu-node--d2').length;
    const d3 = document.querySelectorAll('.menu-node--d3').length;
    return { l1, groups, leaves, d2, d3 };
  })()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
