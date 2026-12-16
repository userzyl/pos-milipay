const fs=require('fs');
let f1='pay-web/apps/op/src/views/channel/edit/ChannelEditForm.vue';
let t1=fs.readFileSync(f1,'utf8');
t1=t1.replace(/当前状态：<strong>\{\{ current\.channel_status \}\}<\/strong>。下线（OFFLINE）前必须先摘路由并等在途清零，\s*否则在途交易会瞬间失败；维护中（MAINTAIN）新单返回明确维护错误。/,
  "当前状态：<strong>{{ statusLabel('channelStatus', current.channel_status) }}</strong>。下线前必须先摘路由并等在途清零，\n      否则在途交易会瞬间失败；维护中新单返回明确维护错误。");
fs.writeFileSync(f1,t1);
let f2='pay-web/apps/op/src/views/channel/edit/SourceCreateForm.vue';
let t2=fs.readFileSync(f2,'utf8');
t2=t2.replace(/\{\{ SOURCE_STATUS_FLOW\.join\(' → '\) \}\}。到 <code>OFFLINE<\/code> 之后/,
  "{{ SOURCE_STATUS_FLOW.map((code) => statusLabel('sourceStatus', code)).join(' → ') }}。到达「已下线」之后");
fs.writeFileSync(f2,t2);
console.log('done', t1.includes('statusLabel('), t2.includes("statusLabel('sourceStatus'"));
