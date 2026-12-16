-- V50（TRD-08）：渠道接口地址配置表。适配器只做 HTTP，不硬编码路径；
-- 每个渠道的每个场景（主扫/被扫/小程序/H5/APP）由本表提供接口路径与 HTTP 方法。
CREATE TABLE `channel_api_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间 UTC',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间 UTC',
  `created_by` VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '创建人',
  `updated_by` VARCHAR(64) NULL DEFAULT NULL COMMENT '最后修改人',
  `trace_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '链路追踪',
  `channel_code` VARCHAR(16) NOT NULL COMMENT '渠道编码',
  `scene_code` VARCHAR(32) NOT NULL COMMENT '场景：NATIVE/MICROPAY/JSAPI/H5/APP',
  `api_path` VARCHAR(256) NOT NULL COMMENT '接口路径或渠道 API 方法名',
  `http_method` VARCHAR(8) NOT NULL DEFAULT 'POST' COMMENT 'HTTP 方法',
  `content_type` VARCHAR(64) NULL DEFAULT NULL COMMENT '请求内容类型',
  `status` VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
  `remark` VARCHAR(256) NULL DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_1` (`channel_code`,`scene_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='渠道接口地址配置（场景路由）';

INSERT INTO `channel_api_config`
  (`channel_code`, `scene_code`, `api_path`, `http_method`, `content_type`, `status`, `remark`) VALUES
  ('WXPAY', 'NATIVE',    '/v3/pay/transactions/native', 'POST', 'application/json', 'ENABLED', '主扫：返回 code_url'),
  ('WXPAY', 'MICROPAY',  '/v3/pay/transactions/codepay', 'POST', 'application/json', 'ENABLED', '被扫：付款码支付'),
  ('WXPAY', 'JSAPI',     '/v3/pay/transactions/jsapi',  'POST', 'application/json', 'ENABLED', '公众号/小程序支付'),
  ('WXPAY', 'H5',        '/v3/pay/transactions/h5',     'POST', 'application/json', 'ENABLED', 'H5 支付'),
  ('WXPAY', 'APP',       '/v3/pay/transactions/app',    'POST', 'application/json', 'ENABLED', 'APP 支付'),
  ('ALIPAY', 'NATIVE',   'alipay.trade.precreate',      'POST', 'application/x-www-form-urlencoded', 'ENABLED', '主扫：返回 qr_code'),
  ('ALIPAY', 'MICROPAY', 'alipay.trade.pay',            'POST', 'application/x-www-form-urlencoded', 'ENABLED', '被扫：付款码支付'),
  ('ALIPAY', 'JSAPI',    'alipay.trade.create',         'POST', 'application/x-www-form-urlencoded', 'ENABLED', '小程序/生活号支付'),
  ('ALIPAY', 'H5',       'alipay.trade.wap.pay',        'POST', 'application/x-www-form-urlencoded', 'ENABLED', 'H5 支付'),
  ('ALIPAY', 'APP',      'alipay.trade.app.pay',        'POST', 'application/x-www-form-urlencoded', 'ENABLED', 'APP 支付');
