-- 上线前清理 V8 staging seed。默认只删除 staging 测试账号及其会话/日志/角色绑定，
-- 保留 tenant_lease('0')、role(ADMIN)、permission_code 与 role_permission（正式管理员仍需要）。
-- 幂等：重复执行不会报错；仅删除 login_name='admin' 且 user_no='U0001' 且密码为 {noop} 的账号。
-- 执行前必须备份（formal-admin.ps1 会强制要求）。
START TRANSACTION;

SELECT 'before' AS phase, user_no, login_name, tenant_id, status
FROM sys_user WHERE tenant_id = '0' AND user_no = 'U0001';

DELETE FROM user_session WHERE user_id = 'U0001';
DELETE FROM login_log WHERE user_id = 'U0001';
DELETE FROM user_role WHERE tenant_id = '0' AND user_id = 'U0001';
DELETE FROM sys_user
WHERE tenant_id = '0' AND user_no = 'U0001' AND login_name = 'admin'
  AND password_hash LIKE '{noop}%';

SELECT 'after' AS phase,
       (SELECT COUNT(*) FROM sys_user WHERE tenant_id='0' AND user_no='U0001') AS seed_user_rows,
       (SELECT COUNT(*) FROM user_role WHERE tenant_id='0' AND user_id='U0001') AS seed_role_rows,
       (SELECT COUNT(*) FROM user_session WHERE user_id='U0001') AS seed_session_rows;

COMMIT;
