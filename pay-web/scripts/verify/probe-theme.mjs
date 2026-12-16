import { Cdp } from './cdp.mjs'
const cdp = await Cdp.connect()
try {
  await cdp.goto('http://127.0.0.1:5299/admin/login', 2500)
  const before = await cdp.eval(`(() => {
    const cs = getComputedStyle(document.documentElement);
    return { attr: document.documentElement.getAttribute('data-theme'), theme: document.documentElement.dataset.theme,
      surface1: cs.getPropertyValue('--surface-1').trim(), surface0: cs.getPropertyValue('--surface-0').trim(),
      page: cs.getPropertyValue('--page').trim() };
  })()`)
  console.log('初始:', JSON.stringify(before))
  await cdp.eval(`document.documentElement.setAttribute('data-theme','light')`)
  await new Promise(r=>setTimeout(r,400))
  const afterAttr = await cdp.eval(`(() => {
    const cs = getComputedStyle(document.documentElement);
    return { attr: document.documentElement.getAttribute('data-theme'),
      surface1: cs.getPropertyValue('--surface-1').trim(), surface0: cs.getPropertyValue('--surface-0').trim(),
      page: cs.getPropertyValue('--page').trim(), bodyBg: getComputedStyle(document.body).backgroundColor };
  })()`)
  console.log('setAttribute light 后:', JSON.stringify(afterAttr))
  await cdp.eval(`document.documentElement.dataset.theme='light'`)
  await new Promise(r=>setTimeout(r,400))
  const afterDs = await cdp.eval(`(() => {
    const cs = getComputedStyle(document.documentElement);
    return { attr: document.documentElement.getAttribute('data-theme'),
      surface1: cs.getPropertyValue('--surface-1').trim(), surface0: cs.getPropertyValue('--surface-0').trim(),
      bodyBg: getComputedStyle(document.body).backgroundColor };
  })()`)
  console.log('dataset.theme light 后:', JSON.stringify(afterDs))
  await cdp.screenshot('docs/refactor-v7/shots/probe-light.png')
} finally { cdp.close() }
