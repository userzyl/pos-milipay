import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
const PAGES = ['/admin/','/admin/channel/channels','/admin/finance/settlements','/admin/govern/logs/op','/admin/risk/rules']
const SIZES = [[1920,1080,'1920'],[1600,1000,'1600'],[1366,768,'1366'],[1200,900,'1200'],[1024,768,'1024'],[820,1024,'820'],[480,900,'480'],[375,812,'375']]
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2200)
  await cdp.eval('localStorage.clear()')
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2000)
  await cdp.typeInto('input','PLATFORM',{index:0}); await cdp.typeInto('input','admin',{index:1}); await cdp.typeInto('input','Mili@2026',{index:2})
  const b = await cdp.eval(`(()=>{const x=[...document.querySelectorAll('button')].find(n=>n.innerText.includes('登录'));if(!x)return null;const r=x.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`)
  if(b) await cdp.clickAt(b.x,b.y); await cdp.waitFor('!location.pathname.includes("login")',{timeout:15000})
  const bad = []
  for (const p of PAGES) {
    for (const [w,h,name] of SIZES) {
      await cdp.setViewport(w,h)
      await cdp.goto('about:blank',100)
      await cdp.goto('http://127.0.0.1:5299'+p, 1400)
      const r = await cdp.eval(`(() => {
        const de = document.documentElement;
        const overflow = de.scrollWidth - window.innerWidth;
        // 找跑出视口右边的元素
        const off = [...document.querySelectorAll('#pay-console-content *')].filter(e=>{
          const r=e.getBoundingClientRect(); return r.width>0 && r.right > window.innerWidth + 4;
        }).slice(0,3).map(e=>e.className||e.tagName);
        return { overflow, off };
      })()`)
      if (r.overflow > 2 || r.off.length) bad.push({ p, size:name, overflow:r.overflow, offenders:r.off })
    }
  }
  await cdp.setViewport(1600,1000)
  console.log(`检查 ${PAGES.length} 页 × ${SIZES.length} 档 = ${PAGES.length*SIZES.length} 组合`)
  console.log(`溢出问题: ${bad.length}`)
  for (const x of bad.slice(0,14)) console.log(`  ${x.size} ${x.p} 溢出${x.overflow}px ${JSON.stringify(x.offenders)}`)
} finally { cdp.close() }
