-- V61（P1 B-20 / §5.5.6、§5.5.9、§14.2）：注销六闸 / 转签 / 停机档位的权限码登记。
--
-- 背景：本轮新增 7 个治理端点，最初复用了 saas.tenant.status / page / detail 三个聚合码，
-- 触发 N-P2-6「一码一接口」门禁（scripts/check-permission-snapshot.mjs 的 CODE_MULTI_OPERATION）。
-- 聚合码保留为语义标签，接口改用逐动作码。
--
-- page_ref 依据 08 页面清单：租户与账单状态机在 P-OP-10（商业化）/ P-OP-11（平台治理）。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('saas.tenant.cancelcheck','租户注销六闸校验','saas','tenant','cancelcheck','P-OP-10','/v1/admin/govern/tenants/cancellation-check','L3','PUBLISHED',NOW(3),'v61'),
  ('saas.tenant.degraderead','停机档位读取','saas','tenant','degraderead','P-OP-10','/v1/admin/govern/tenants/degrade','L1','PUBLISHED',NOW(3),'v61'),
  ('saas.tenant.degradeapply','停机档位定档','saas','tenant','degradeapply','P-OP-10','/v1/admin/govern/tenants/degrade','L3','PUBLISHED',NOW(3),'v61'),
  ('saas.tenant.signovercreate','商户转签发起','saas','tenant','signovercreate','P-OP-10','/v1/admin/govern/signover/create','L3','PUBLISHED',NOW(3),'v61'),
  ('saas.tenant.signovercomplete','商户转签完成','saas','tenant','signovercomplete','P-OP-10','/v1/admin/govern/signover/complete','L3','PUBLISHED',NOW(3),'v61'),
  ('saas.tenant.signoverlist','商户转签列表','saas','tenant','signoverlist','P-OP-10','/v1/admin/govern/signover/list','L1','PUBLISHED',NOW(3),'v61'),
  ('saas.tenant.signoverclear','服务商清退前置校验','saas','tenant','signoverclear','P-OP-10','/v1/admin/govern/signover/clearance-check','L2','PUBLISHED',NOW(3),'v61');

-- 平台超管角色默认持有：治理动作只对平台域开放（接口层另有 requirePlatform 双保险）。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, c.perm_code, 'v61', NOW(3)
FROM `role` r
JOIN `permission_code` c
  ON c.perm_code IN ('saas.tenant.cancelcheck','saas.tenant.degraderead','saas.tenant.degradeapply',
                     'saas.tenant.signovercreate','saas.tenant.signovercomplete',
                     'saas.tenant.signoverlist','saas.tenant.signoverclear')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
