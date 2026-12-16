const fs=require('fs');
const edits = [
 ['pay-web/apps/dm/src/views/DmChannelSignView.vue', [
   ["{{ text === 'SIGNED' ? '已签约' : text === 'NOT_SIGNED' ? '未签约' : text }}", "{{ text === 'SIGNED' ? '已签约' : text === 'NOT_SIGNED' ? '未签约' : '未知状态' }}"]
 ]],
 ['pay-web/apps/op/src/views/channel/edit/ChannelEditForm.vue', [
   ["import { createIdempotencyKey, describeRequestError, formatDate } from '@pos-web/shared'", "import { createIdempotencyKey, describeRequestError, formatDate, statusLabel } from '@pos-web/shared'"],
   ["<dd>{{ current.channel_status }}</dd>", "<dd>{{ statusLabel('channelStatus', current.channel_status) }}</dd>"],
   ["当前状态：<strong>{{ current.channel_status }}</strong>。下线（OFFLINE）前必须先摘路由并等在途清零，\n      否则在途交易会瞬间失败；维护中（MAINTAIN）新单返回明确维护错误。", "当前状态：<strong>{{ statusLabel('channelStatus', current.channel_status) }}</strong>。下线前必须先摘路由并等在途清零，\n      否则在途交易会瞬间失败；维护中新单返回明确维护错误。"]
 ]],
 ['pay-web/apps/op/src/views/channel/edit/SourceCreateForm.vue', [
   ["import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'", "import { createIdempotencyKey, describeRequestError, statusLabel } from '@pos-web/shared'"],
   ["：{{ SOURCE_STATUS_FLOW.join(' → ') }}。到 <code>OFFLINE</code> 之后\n      <strong>不可再启用</strong>", "：{{ SOURCE_STATUS_FLOW.map((code) => statusLabel('sourceStatus', code)).join(' → ') }}。到达「已下线」之后\n      <strong>不可再启用</strong>"]
 ]],
 ['pay-web/apps/op/src/views/govern/DictsView.vue', [
   ["{{ TONE_LABEL[String(record.tone)] ?? record.tone }}", "{{ TONE_LABEL[String(record.tone)] ?? '默认' }}"]
 ]],
 ['pay-web/apps/op/src/views/govern/accounts/AccountRowOps.vue', [
   ["SCOPE_LABEL[record.data_scope] ?? record.data_scope", "SCOPE_LABEL[record.data_scope] ?? '未知数据域'"]
 ]],
 ['pay-web/apps/op/src/views/govern/RolesPanel.vue', [
   ["SCOPE_LABEL[String(record.data_scope ?? '')] ?? record.data_scope", "SCOPE_LABEL[String(record.data_scope ?? '')] ?? '未知数据域'"]
 ]],
 ['pay-web/apps/op/src/views/govern/UserOrgPanel.vue', [
   ["SCOPE_LABEL[row.data_scope] ?? row.data_scope", "SCOPE_LABEL[row.data_scope] ?? '未知数据域'"]
 ]],
 ['pay-web/apps/op/src/views/govern/logs/LogTablePanel.vue', [
   ["RESULT_LABEL[String(record.result)]?.label ?? record.result ?? '—'", "RESULT_LABEL[String(record.result)]?.label ?? '未知结果'"]
 ]],
 ['pay-web/apps/op/src/views/govern/logs/LogDetailDrawer.vue', [
   ["RESULT_LABEL[props.detail.result]?.label ?? props.detail.result ?? '—'", "RESULT_LABEL[props.detail.result]?.label ?? '未知结果'"]
 ]],
 ['pay-web/apps/op/src/views/govern/job-definitions/JobTable.vue', [
   ["CATEGORY_LABEL[String(record.category ?? '')] ?? text", "CATEGORY_LABEL[String(record.category ?? '')] ?? '未知类别'"],
   ["DIMENSION_LABEL[String(record.dimension ?? '')] ?? text", "DIMENSION_LABEL[String(record.dimension ?? '')] ?? '未知维度'"],
   ["JOB_STATUS_LABEL[String(record.status ?? '')] ?? text", "JOB_STATUS_LABEL[String(record.status ?? '')] ?? '未知状态'"]
 ]],
 ['pay-web/apps/op/src/views/govern/job-definitions/JobRules.vue', [
   ["资金类新建默认 DISABLED，", "资金类新建默认「停用」，"]
 ]],
 ['pay-web/apps/op/src/views/merchant/qualification/QualificationTable.vue', [
   ["TYPE_LABEL[String(record.qual_type ?? '')] ?? text", "TYPE_LABEL[String(record.qual_type ?? '')] ?? '未知类型'"],
   ["STATUS_LABEL[String(record.status ?? '')] ?? text", "STATUS_LABEL[String(record.status ?? '')] ?? '未知状态'"],
   ["ANNUAL_CHECK_LABEL[String(record.annual_check ?? '')] ?? '—'", "ANNUAL_CHECK_LABEL[String(record.annual_check ?? '')] ?? '未核验'"]
 ]],
 ['pay-web/apps/op/src/views/channel/credential/CredentialTable.vue', [
   ["CREDENTIAL_TYPE_LABEL[String(record.credential_type ?? '')] ?? text", "CREDENTIAL_TYPE_LABEL[String(record.credential_type ?? '')] ?? '未知类型'"],
   ["CREDENTIAL_STATUS_LABEL[String(record.status ?? '')] ?? text", "CREDENTIAL_STATUS_LABEL[String(record.status ?? '')] ?? '未知状态'"]
 ]],
 ['pay-web/apps/op/src/views/merchant/deactivate/DeactivateList.vue', [
   ["DEACTIVATE_STATUS_LABEL[String(record.status ?? '')] ?? text", "DEACTIVATE_STATUS_LABEL[String(record.status ?? '')] ?? '未知状态'"]
 ]],
 ['pay-web/apps/op/src/views/merchant/dm/DmDeactivatePanel.vue', [
   ["提交后生成停用作业单（DRAFT），", "提交后生成停用作业单（草稿），"]
 ]],
 ['pay-web/apps/op/src/views/merchant/dm/DmCreateWizard.vue', [
   ["{{ archiveStatus === 'PENDING_SIGN' ? '待签约（PENDING_SIGN）' : archiveStatus }}", "{{ archiveStatus === 'PENDING_SIGN' ? '待签约' : archiveStatus ? '已受理' : '—' }}"]
 ]],
 ['pay-web/apps/op/src/views/merchant/mch/MchCreatePanel.vue', [
   ["{{ result.status === 'DRAFT' ? '草稿（DRAFT）' : result.status }}", "{{ result.status === 'DRAFT' ? '草稿' : '已受理' }}"]
 ]],
 ['pay-web/apps/op/src/views/risk/RiskHoldPanel.vue', [
   ["{{ record.status === 'ACTIVE' ? '在保' : (record.status ?? '—') }}", "{{ record.status === 'ACTIVE' ? '在保' : record.status === 'RELEASED' ? '已解除' : '—' }}"]
 ]],
 ['pay-web/apps/op/src/views/govern/RegionsView.vue', [
   ["REGION_LEVEL_LABEL[Number(record.level)] ?? record.level", "REGION_LEVEL_LABEL[Number(record.level)] ?? '未知层级'"]
 ]],
 ['pay-web/apps/mch/src/views/MchQualificationsView.vue', [
   ["ANNUAL_CHECK_TEXT[String(text)] ?? text", "ANNUAL_CHECK_TEXT[String(text)] ?? '未核验'"]
 ]],
 ['pay-web/apps/op/src/views/channel/statusmap/ChannelStatusMapView.vue', [
   ["上游渠道的码不统一（`SUCCESS` / `TRADE_SUCCESS` / `0000` 都可能表示成功），", "上游渠道的返回码命名不统一（同样是成功，各渠道的原始码写法各不相同），"]
 ]]
];
let ok=0, miss=[];
for(const [file, pairs] of edits){
  let t=fs.readFileSync(file,'utf8');
  for(const [from,to] of pairs){
    if(!t.includes(from)){ miss.push(file+' :: '+from.slice(0,40)); continue; }
    t=t.split(from).join(to); ok++;
  }
  fs.writeFileSync(file,t);
}
console.log('applied', ok, 'missing', miss.length); miss.forEach(m=>console.log('MISS', m));
