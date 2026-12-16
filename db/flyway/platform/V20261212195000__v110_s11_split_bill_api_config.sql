-- V110（S11 渠道适配器能力补齐）：微信分账族 / 交易账单 / 支付宝撤销接口地址。
--
-- 依据 09 清单 §4.2 官方核实：W17（分账族四接口）、W19（交易账单 GET /v3/bill/tradebill）、
-- A15（支付宝撤销 alipay.trade.cancel）。服务商与直连同一路径，body/query 按
-- sub_mchid / app_auth_token 区分（对齐 V70 口径），故每场景一行、mode=DIRECT。
-- 适配器读取键：SPLIT / SPLIT_RECEIVER / SPLIT_QUERY / SPLIT_REVERSE /
-- SPLIT_REVERSE_QUERY / BILL（WxPayAdapter）与 REVERSE（AlipayAdapter）。
--
-- 银联不插任何配置行：裁决 4 银联本期预留，能力位空集，不建接口配置（UnionPay*
-- 规则类为纯函数预留校验，不发请求）。
--
-- 回滚：
--   DELETE FROM channel_api_config WHERE channel_code='WXPAY' AND scene_code IN
--     ('SPLIT','SPLIT_RECEIVER','SPLIT_QUERY','SPLIT_REVERSE','SPLIT_REVERSE_QUERY','BILL');
--   DELETE FROM channel_api_config WHERE channel_code='ALIPAY' AND scene_code='REVERSE';

INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `mode`, `api_path`, `http_method`, `content_type`, `status`, `remark`)
VALUES
  ('WXPAY', 'SPLIT',              'DIRECT', '/v3/profitsharing/orders', 'POST', 'application/json', 'ENABLED', '分账发起（服务商/直连同路径，body 按凭证区分）'),
  ('WXPAY', 'SPLIT_RECEIVER',     'DIRECT', '/v3/profitsharing/receivers/add', 'POST', 'application/json', 'ENABLED', '添加分账接收方'),
  ('WXPAY', 'SPLIT_QUERY',        'DIRECT', '/v3/profitsharing/orders/{out_order_no}', 'GET', 'application/json', 'ENABLED', '查询分账结果（?transaction_id= 由本地查单换取）'),
  ('WXPAY', 'SPLIT_REVERSE',      'DIRECT', '/v3/profitsharing/return-orders', 'POST', 'application/json', 'ENABLED', '分账回退'),
  ('WXPAY', 'SPLIT_REVERSE_QUERY','DIRECT', '/v3/profitsharing/return-orders/{out_return_no}', 'GET', 'application/json', 'ENABLED', '查询回退结果（F02：未知不退本金）'),
  ('WXPAY', 'BILL',               'DIRECT', '/v3/bill/tradebill', 'GET', 'application/json', 'ENABLED', '交易账单（每日 10 点后出昨日账单；download_url 5 分钟有效，下载跳过验签）'),
  ('ALIPAY', 'REVERSE',           'DIRECT', 'alipay.trade.cancel', 'POST', 'application/x-www-form-urlencoded', 'ENABLED', '支付宝撤销（A15：仅超时/未知可撤；action=refund 已支付走退款）')
ON DUPLICATE KEY UPDATE `api_path` = VALUES(`api_path`), `remark` = VALUES(`remark`);
