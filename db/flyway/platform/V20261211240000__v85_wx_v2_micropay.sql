-- V85（S13 / 裁决 21）：微信 V2 付款码客户端落地的数据侧变更。
--
-- 1) 能力矩阵：WXPAY/MICROPAY 随实现一起插入，避免"路由认为可被扫、适配器未实现"的窗口。
-- 2) 接口路径：付款码按官方现行文档改回 V2（W20："付款码支付目前仍为V2接口"）。
-- 3) 撤销：新增 V2 撤销路径（双向证书），与退款严格区分。
-- 4) 凭证：APIv2 密钥（32 字节）与商户 API 证书 PEM（V2 撤销双向 TLS；与 APIv3 同一套证书）。
--
-- 回滚说明：
--   DELETE FROM channel_capability WHERE channel_code='WXPAY' AND scene_code='MICROPAY' AND version='v85';
--   DELETE FROM channel_api_config WHERE channel_code='WXPAY' AND scene_code='REVERSE';
--   UPDATE channel_api_config SET api_path='/v3/pay/transactions/codepay',
--          content_type='application/json' WHERE channel_code='WXPAY' AND scene_code='MICROPAY' AND mode='DIRECT';
--   UPDATE channel_api_config SET api_path='/v3/pay/partner/transactions/codepay',
--          content_type='application/json' WHERE channel_code='WXPAY' AND scene_code='MICROPAY' AND mode='PARTNER';
--   注意：原路径是官方不存在的路径，回滚等于关闭微信被扫。
--   ALTER TABLE source_credential DROP COLUMN v2_api_key_cipher, DROP COLUMN client_cert_pem_cipher;

INSERT INTO `channel_capability`
  (`channel_code`, `scene_code`, `supported`, `version`, `effective_from`)
VALUES
  ('WXPAY', 'MICROPAY', 1, 'v85', NOW(3))
ON DUPLICATE KEY UPDATE `supported` = VALUES(`supported`);

UPDATE `channel_api_config`
   SET `api_path` = '/pay/micropay',
       `content_type` = 'text/xml',
       `remark` = '被扫：付款码支付（V2 XML）'
 WHERE `channel_code` = 'WXPAY'
   AND `scene_code` = 'MICROPAY'
   AND `mode` = 'DIRECT';

UPDATE `channel_api_config`
   SET `api_path` = '/pay/micropay',
       `content_type` = 'text/xml',
       `remark` = '服务商被扫：付款码支付（V2 XML）'
 WHERE `channel_code` = 'WXPAY'
   AND `scene_code` = 'MICROPAY'
   AND `mode` = 'PARTNER';

INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `mode`, `api_path`, `http_method`, `content_type`, `status`, `remark`)
VALUES
  ('WXPAY', 'REVERSE', 'DIRECT',  '/secapi/pay/reverse', 'POST', 'text/xml', 'ENABLED', '撤销（V2 双向证书，7 天内）'),
  ('WXPAY', 'REVERSE', 'PARTNER', '/secapi/pay/reverse', 'POST', 'text/xml', 'ENABLED', '服务商撤销（V2 双向证书）')
ON DUPLICATE KEY UPDATE `api_path` = VALUES(`api_path`);

ALTER TABLE `source_credential`
  ADD COLUMN `v2_api_key_cipher` VARCHAR(1024) NULL DEFAULT NULL
      COMMENT '微信 APIv2 密钥（32 字节，密文，只写不读）' AFTER `alipay_root_cert_cipher`,
  ADD COLUMN `client_cert_pem_cipher` TEXT NULL DEFAULT NULL
      COMMENT '微信商户 API 证书 PEM（密文）；V2 撤销双向 TLS 用' AFTER `v2_api_key_cipher`;
