-- V70（M05）：微信/支付宝退款接口地址。
--
-- W09/W10：服务商与直连同一路径，靠 body/query 的 sub_mchid 区分（不存在 /partner/refund/*）。
-- A12/A13：支付宝退款/退款查询方法名。

INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `mode`, `api_path`, `http_method`, `content_type`, `status`, `remark`)
VALUES
  ('WXPAY', 'REFUND', 'DIRECT', '/v3/refund/domestic/refunds', 'POST', 'application/json', 'ENABLED', '直连退款'),
  ('WXPAY', 'REFUND', 'PARTNER', '/v3/refund/domestic/refunds', 'POST', 'application/json', 'ENABLED', '服务商退款（body sub_mchid）'),
  ('WXPAY', 'REFUND_QUERY', 'DIRECT', '/v3/refund/domestic/refunds/{out_refund_no}', 'GET', 'application/json', 'ENABLED', '直连退款查询'),
  ('WXPAY', 'REFUND_QUERY', 'PARTNER', '/v3/refund/domestic/refunds/{out_refund_no}', 'GET', 'application/json', 'ENABLED', '服务商退款查询（?sub_mchid=）'),
  ('ALIPAY', 'REFUND', 'DIRECT', 'alipay.trade.refund', 'POST', 'application/x-www-form-urlencoded', 'ENABLED', '支付宝退款'),
  ('ALIPAY', 'REFUND', 'PARTNER', 'alipay.trade.refund', 'POST', 'application/x-www-form-urlencoded', 'ENABLED', '支付宝 ISV 退款'),
  ('ALIPAY', 'REFUND_QUERY', 'DIRECT', 'alipay.trade.fastpay.refund.query', 'POST', 'application/x-www-form-urlencoded', 'ENABLED', '支付宝退款查询'),
  ('ALIPAY', 'REFUND_QUERY', 'PARTNER', 'alipay.trade.fastpay.refund.query', 'POST', 'application/x-www-form-urlencoded', 'ENABLED', '支付宝 ISV 退款查询')
ON DUPLICATE KEY UPDATE
  `api_path` = VALUES(`api_path`),
  `http_method` = VALUES(`http_method`),
  `status` = 'ENABLED';
