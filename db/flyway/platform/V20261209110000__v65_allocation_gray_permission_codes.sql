-- V65（P1 B-24 / B-25）：号源分配、审批升级、路由灰度的权限码登记。
--
-- 背景：B-24/B-25 的领域规则（SourceAllocationRules / ApprovalEscalation / RouteGrayRelease）
-- 之前只有单测没有业务入口，等于死代码。本次接入 8 个管理端点，按 N-P2-6「一码一接口」
-- 每端点一个独立码，不复用聚合码。
-- page_ref 依据 08 页面清单：P-OP-12（运营/渠道与号源）、P-OP-05（路由规则）、P-OP-11（平台治理）。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('channel.allocation.read','号源分配列表（按号源）','channel','allocation','read','P-OP-12','/v1/admin/source/allocations','L1','PUBLISHED',NOW(3),'v65'),
  ('channel.allocation.bymch','号源分配列表（按商户）','channel','allocation','bymch','P-OP-12','/v1/admin/source/allocations/by-merchant','L1','PUBLISHED',NOW(3),'v65'),
  ('channel.allocation.grant','号源额度分配','channel','allocation','grant','P-OP-12','/v1/admin/source/allocation/grant','L3','PUBLISHED',NOW(3),'v65'),
  ('channel.allocation.revoke','号源额度回收','channel','allocation','revoke','P-OP-12','/v1/admin/source/allocation/revoke','L3','PUBLISHED',NOW(3),'v65'),
  ('channel.allocation.quotaread','号源额度查看','channel','allocation','quotaread','P-OP-12','/v1/admin/source/allocation/quota','L1','PUBLISHED',NOW(3),'v65'),
  ('channel.allocation.quota','号源总额度与机动比例设置','channel','allocation','quota','P-OP-12','/v1/admin/source/allocation/quota','L3','PUBLISHED',NOW(3),'v65'),
  ('gov.approval.escalate','审批节点超时升级手动触发','gov','approval','escalate','P-OP-11','/v1/admin/govern/approvals/escalate','L2','PUBLISHED',NOW(3),'v65'),
  ('route.gray.read','灰度发布详情','route','gray','read','P-OP-05','/v1/admin/route/gray/detail','L1','PUBLISHED',NOW(3),'v65'),
  ('route.gray.list','灰度发布列表','route','gray','list','P-OP-05','/v1/admin/route/gray/list','L1','PUBLISHED',NOW(3),'v65'),
  ('route.gray.start','发起灰度发布','route','gray','start','P-OP-05','/v1/admin/route/gray/start','L3','PUBLISHED',NOW(3),'v65'),
  ('route.gray.promote','灰度放量（逐档）','route','gray','promote','P-OP-05','/v1/admin/route/gray/promote','L3','PUBLISHED',NOW(3),'v65'),
  ('route.gray.rollback','灰度一键回退','route','gray','rollback','P-OP-05','/v1/admin/route/gray/rollback','L3','PUBLISHED',NOW(3),'v65');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v65', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('channel.allocation.read','channel.allocation.bymch',
                     'channel.allocation.grant','channel.allocation.revoke',
                     'channel.allocation.quotaread','channel.allocation.quota',
                     'gov.approval.escalate',
                     'route.gray.read','route.gray.list','route.gray.start',
                     'route.gray.promote','route.gray.rollback')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
