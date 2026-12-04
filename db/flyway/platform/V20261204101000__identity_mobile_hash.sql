-- P2-01 SMS login needs a deterministic, indexed mobile lookup.
-- 26 T-12 only defines mobile_cipher (encrypted) and mobile_mask (display), neither is searchable by hash.
ALTER TABLE sys_user
  ADD COLUMN mobile_hash CHAR(64) NULL DEFAULT NULL COMMENT '手机号哈希（短信登录查找，不落明文）' AFTER mobile_mask,
  ADD KEY idx_mobile_hash (tenant_id, mobile_hash);
