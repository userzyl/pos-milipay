-- v23：补齐 §4.11.3 支付宝 PC 场景接口配置（alipay.trade.page.pay）。
-- 仅新增一行；不修改历史配置，避免影响已生效的号源路由。
INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `api_path`, `http_method`, `content_type`, `status`, `remark`)
VALUES
  ('ALIPAY', 'PAGE', 'alipay.trade.page.pay', 'POST',
   'application/x-www-form-urlencoded', 'ENABLED', 'PC 网页扫码（§4.11.3，返回 form）')
ON DUPLICATE KEY UPDATE `remark` = VALUES(`remark`);
