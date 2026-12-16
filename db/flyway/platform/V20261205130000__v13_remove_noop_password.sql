-- V13：清除 {noop} 种子密码（审计 02-F1 / Q-25 / 用户修正 #1）
-- V9 的 staging seed 使用 {noop}ChangeMe123!；Flyway 只增不改，故新增本迁移做幂等替换。
-- 新库/CI 会先执行 V9 再执行本迁移，最终库内不再存在 {noop} 哈希。
-- 正式库若已有其它 {noop} 账号，用 scripts/db/cleanup_staging_seed.sql 清理并走 onboarding 重建。

UPDATE `sys_user`
SET `password_hash` = '{bcrypt}$2a$10$Axcylp2pT9evrjvvns/JD.4wbkNbE9mRwFPnUbP08reyOv0t/679i',
    `pwd_must_change` = 1,
    `updated_by` = 'v13-noop-cleanup',
    `updated_at` = NOW(3)
WHERE `login_name` = 'admin'
  AND `password_hash` LIKE '{noop}%';
