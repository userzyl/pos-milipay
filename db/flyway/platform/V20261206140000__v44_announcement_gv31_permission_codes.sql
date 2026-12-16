-- V44：GV-31 公告管理（07-7 平台运营，P1）。
-- 表沿用 V6 已建 `announcement`（T-116，platform 库）：scope=PLATFORM/SP/MCH 承担“按角色”，
-- tenant_id 承担“按租户定向”，发布/下线动作写 op_log 留痕；本迁移只登记权限码与授权，不改表结构。
-- 页面映射（01/08 菜单派生）：管理端 P-OP-11 平台治理（⑪）、服务商端 P-SP-09 公告与工单、
-- 商户端 P-MC-11 公告与帮助；服务商角色模板缺失问题属既有决策项，本次按 V26 惯例只授 tenant=0 ADMIN。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('gov.announcement.page','公告分页查询','gov','announcement','page','P-OP-11','/v1/admin/govern/announcements','L1','PUBLISHED',NOW(3),'v44'),
  ('gov.announcement.detail','公告详情','gov','announcement','detail','P-OP-11','/v1/admin/govern/announcements/detail','L1','PUBLISHED',NOW(3),'v44'),
  ('gov.announcement.write','公告新建/编辑','gov','announcement','write','P-OP-11','/v1/admin/govern/announcements','L2','PUBLISHED',NOW(3),'v44'),
  ('gov.announcement.publish','公告发布','gov','announcement','publish','P-OP-11','/v1/admin/govern/announcements/publish','L2','PUBLISHED',NOW(3),'v44'),
  ('gov.announcement.offline','公告下线','gov','announcement','offline','P-OP-11','/v1/admin/govern/announcements/offline','L2','PUBLISHED',NOW(3),'v44'),
  ('mch.announcement.read','商户端公告列表','mch','announcement','read','P-MC-11','/v1/mch/announcements','L1','PUBLISHED',NOW(3),'v44'),
  ('sp.announcement.read','服务商端公告列表','sp','announcement','read','P-SP-09','/v1/partner/announcements','L1','PUBLISHED',NOW(3),'v44')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name), page_ref = VALUES(page_ref),
    api_ref = VALUES(api_ref), status = 'PUBLISHED';

-- 1) 管理端五码：平台运营 ADMIN（tenant=0）。
INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v44', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code IN ('gov.announcement.page','gov.announcement.detail','gov.announcement.write',
                     'gov.announcement.publish','gov.announcement.offline')
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';

-- 2) 服务商端一码：V26 惯例（SP 角色模板未建，属既有决策项，先授 tenant=0 ADMIN）。
INSERT IGNORE INTO `role_permission`
  (`tenant_id`, `role_id`, `perm_code`, `granted_by`, `granted_at`)
SELECT r.tenant_id, r.id, p.perm_code, 'v44', NOW(3)
FROM `role` r
JOIN `permission_code` p
  ON p.perm_code = 'sp.announcement.read'
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';

-- 3) 商户端一码：模板兜底（与 V36/V43 等价、幂等），再按模板身份补授。
INSERT INTO `role` (role_code, role_name, tenant_id, owner_type, builtin, status, remark)
VALUES ('MCH_ADMIN','商户管理员','0','MCH',1,'ACTIVE','商户端角色模板')
ON DUPLICATE KEY UPDATE status='ACTIVE', remark=VALUES(remark);

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, p.perm_code, 'v44', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.tenant_id = '0' AND r.role_code = 'MCH_ADMIN'
     AND p.perm_code = 'mch.announcement.read';

-- 4) 既有租户的 ACTIVE MCH_ADMIN 角色补授（谓词与 V38/V43 一致）。
INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT r.tenant_id, r.id, p.perm_code, 'v44', NOW(3)
FROM `role` r JOIN `permission_code` p
  ON r.owner_type = 'MCH' AND r.tenant_id <> '0'
     AND r.role_code = 'MCH_ADMIN' AND r.status = 'ACTIVE'
     AND p.perm_code = 'mch.announcement.read';
