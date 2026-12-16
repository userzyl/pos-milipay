-- V66（P0-02 / §4.7 L959、§4.11.2 L1143）：微信服务商付款码路径纠正。
--
-- V51 把 WXPAY/MICROPAY/PARTNER 配成了 /v3/pay/partner/transactions/jsapi，
-- 付款码（被扫）应走同步扣款接口 /v3/pay/partner/transactions/codepay。
-- 只改这一行；直连侧 V50 的 /v3/pay/transactions/codepay 不动。
-- 唯一键 (channel_code, scene_code, mode)，重复执行影响 0 行。

UPDATE `channel_api_config`
   SET `api_path` = '/v3/pay/partner/transactions/codepay',
       `remark`   = '服务商被扫（付款码 codepay 同步扣款）'
 WHERE `channel_code` = 'WXPAY'
   AND `scene_code` = 'MICROPAY'
   AND `mode` = 'PARTNER';
