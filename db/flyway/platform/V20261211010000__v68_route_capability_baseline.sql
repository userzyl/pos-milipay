-- V68（M01 / R-4.2-02、R-4.7-02）：渠道能力矩阵出厂基线。
--
-- 只插"已确认支持"的渠道×场景：
--   ALIPAY：NATIVE/MICROPAY/JSAPI/H5/APP
--   WXPAY ：NATIVE/JSAPI/H5/APP
-- 不插 WXPAY/MICROPAY：裁决 21 要求该行随 S13（微信 V2 付款码客户端）的迁移一起插入，
-- 避免"路由认为可被扫、适配器未实现"的窗口。
-- 不插 UNIONPAY/DCEP 任何行：裁决 4 本期不实现银联，能力声明为空集。
--
-- 唯一键 (channel_code, scene_code, version)：重复执行只把 supported 置 1。

INSERT INTO `channel_capability`
  (`channel_code`, `scene_code`, `supported`, `version`, `effective_from`)
VALUES
  ('ALIPAY', 'NATIVE',   1, 'v68', NOW(3)),
  ('ALIPAY', 'MICROPAY', 1, 'v68', NOW(3)),
  ('ALIPAY', 'JSAPI',    1, 'v68', NOW(3)),
  ('ALIPAY', 'H5',       1, 'v68', NOW(3)),
  ('ALIPAY', 'APP',      1, 'v68', NOW(3)),
  ('WXPAY',  'NATIVE',   1, 'v68', NOW(3)),
  ('WXPAY',  'JSAPI',    1, 'v68', NOW(3)),
  ('WXPAY',  'H5',       1, 'v68', NOW(3)),
  ('WXPAY',  'APP',      1, 'v68', NOW(3))
ON DUPLICATE KEY UPDATE `supported` = VALUES(`supported`);
