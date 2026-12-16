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
    const nav = document.querySelector('nav, aside');
    const all = [...document.querySelectorAll('aside a, nav a')];
    const classes = new Set();
    document.querySelectorAll('aside *, nav *').forEach(e => {
      if (e.className && typeof e.className === 'string') e.className.split(/\\s+/).forEach(c => { if (c) classes.add(c) });
    });
    const crumb = document.querySelectorAll('[aria-label="面包屑"] *, .pay-console__crumbs *');
    return {
      asideLinks: all.length,
      linkClasses: [...new Set(all.map(a=>a.className))].slice(0,10),
      allNavClasses: [...classes].filter(c=>/l1|l2|l3|level|group|node|leaf|crumb/i.test(c)).slice(0,30),
      crumbHtml: (document.querySelector('[aria-label="面包屑"], .pay-console__crumbs')?.outerHTML || '').slice(0,600)
    };
  })()`)
  console.log(JSON.stringify(r,null,1))
} finally { cdp.close() }
