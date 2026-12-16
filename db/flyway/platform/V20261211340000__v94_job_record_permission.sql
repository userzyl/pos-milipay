-- V94（S09）：执行记录查询权限码。
-- 回滚：删除 job.record.read 权限码及授予。

INSERT INTO `permission_code`
  (perm_code, perm_name, domain, object, action, page_ref, api_ref, risk_level, status, published_at, created_by)
VALUES
  ('job.record.read','任务执行记录查询','job','record','read','P-OP-03','/v1/admin/job/records','L1','PUBLISHED',NOW(3),'v94');

INSERT IGNORE INTO `role_permission` (tenant_id, role_id, perm_code, granted_by, granted_at)
SELECT '0', r.id, 'job.record.read', 'v94', NOW(3)
FROM `role` r
WHERE r.tenant_id = '0' AND r.role_code = 'ADMIN';
