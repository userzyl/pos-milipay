-- V107（M03 P2 补配置）：微信媒体上传接口地址（进件图片资料上传的前置接口）。
--
-- 风格对齐 V89（P-D3 进件接口族配置）：ON DUPLICATE KEY UPDATE 幂等重放；
-- MEDIA_UPLOAD 走服务商主体上传（本平台仅服务商模式进件），与 V89 同为 DIRECT 口径。
--
-- 回滚：
--   DELETE FROM channel_api_config WHERE channel_code='WXPAY' AND scene_code='MEDIA_UPLOAD';

INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `mode`, `api_path`, `http_method`, `content_type`, `status`, `remark`)
VALUES
  ('WXPAY', 'MEDIA_UPLOAD', 'DIRECT', '/v3/merchant/media/upload', 'POST', 'multipart/form-data', 'ENABLED', '微信图片上传（进件资料前置，服务商主体）')
ON DUPLICATE KEY UPDATE `api_path` = VALUES(`api_path`), `remark` = VALUES(`remark`);
