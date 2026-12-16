-- XXL-JOB 注册：MiliPay 执行器组 + 47 个任务（handler 统一 milipayJob，参数为 jobCode）
-- 任务清单 = 6 个专项任务（下文 1/3/4/5/6/7）+ T-01~T-38 全量 38 个（第 8 条）
--            + S04/S07/S02 补注册 3 个（T-QUALIFICATION-EXPIRE / T-FREEZE-EXPIRE / T-39）。
-- 适用：xxl-job-admin 2.4.x（表名 xxl_job_group / xxl_job_info）
-- 幂等：重复执行只更新任务定义，不产生重复行。
-- 注意：trigger_status 口径——有执行器且非资金类 = 1（自动启用）；
--       资金类（FUND，动账任务）= 0 由运维复核后启用，避免空跑/误动账。
--       占位任务（PlaceholderJobExecutor，返回 NOT_IMPLEMENTED）一律保持 0。

INSERT INTO xxl_job_group (app_name, title, address_type, address_list, update_time)
SELECT 'milipay-executor', 'MiliPay支付', 0, NULL, NOW()
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_group WHERE app_name = 'milipay-executor');

SET @group_id = (SELECT id FROM xxl_job_group WHERE app_name = 'milipay-executor' LIMIT 1);

-- 1) 支付成功入账（FIN-01/FIN-02）：每分钟消费 outbox payment.success
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-支付成功入账', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 * * * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-SETTLE-PAYIN', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-SETTLE-PAYIN');

-- 2) 已废弃：T-PAY-QUERY 无执行器，改由 T-18/T-22 承担查单与补偿（M07）

-- 3) 退款超时查单收敛（04 退款三段式）
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-退款超时查单', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 */5 * * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-REFUND-QUERY', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-REFUND-QUERY');

-- 4) 异常池待处理告警/收敛（P2-13 T-21）
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-异常池24h终态', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 */10 * * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-21', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-21');

-- 5) 数据生命周期（归档/销毁，OPS-03）
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-数据生命周期', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 30 2 * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-LIFECYCLE', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-LIFECYCLE');

-- 6) 保证金平台流水补偿（FIN-09）：每 5 分钟重放写失败的 guarantee.flow.compensate
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-保证金流水补偿', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 */5 * * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-GUARANTEE-COMPENSATE', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-GUARANTEE-COMPENSATE');

-- 7) KYC 定期复评（CHN-07）：每日 03:00 把到期 APPROVED 置为 REVIEW_DUE
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-KYC定期复评', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 0 3 * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-KYC-REVIEW', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-KYC-REVIEW');

-- 8) 25 §2 任务清单 T-01~T-38 全量登记。
-- 说明：未实现执行器的任务由 PlaceholderJobExecutor 明确返回 NOT_IMPLEMENTED，
-- 落 job_record 为 FAILED，不伪造成功；trigger_status 保持 0（停止），
-- 执行器补齐后在控制台逐个开启。T-21 已有第 4 条登记，这里用 NOT EXISTS 去重。
CREATE TEMPORARY TABLE `tmp_milipay_task_def` (
  `job_code` VARCHAR(32) NOT NULL,
  `job_desc` VARCHAR(128) NOT NULL,
  `cron` VARCHAR(64) NOT NULL
);

INSERT INTO `tmp_milipay_task_def` (`job_code`, `job_desc`, `cron`) VALUES
  ('T-01', '支付结果补偿', '0 10 1 * * ?'),
  ('T-02', '渠道对账补拉', '0 20 1 * * ?'),
  ('T-03', '分账发放提醒', '0 30 1 * * ?'),
  ('T-04', '分润发放核对', '0 40 1 * * ?'),
  ('T-05', '结算划付提醒', '0 50 1 * * ?'),
  ('T-06', '划付回单拉取', '0 0 2 * * ?'),
  ('T-07', '保证金核对', '0 10 2 * * ?'),
  ('T-08', '尾差归集', '0 20 2 * * ?'),
  ('T-09', '账户余额对平', '0 30 2 * * ?'),
  ('T-10', '资金台账校验', '0 40 2 * * ?'),
  ('T-11', '拉取对账单', '0 30 2 * * ?'),
  ('T-12', '解析对账单', '0 0 3 * * ?'),
  ('T-13', '比对差异', '0 30 3 * * ?'),
  ('T-14', '差异入池', '0 0 4 * * ?'),
  ('T-15', '价税校验', '0 30 4 * * ?'),
  ('T-16', '对账批次归档', '0 0 5 * * ?'),
  ('T-17', '对账汇总上报', '0 30 5 * * ?'),
  ('T-18', '未知态查单', '0 */5 * * * ?'),
  ('T-19', '超时关单', '0 */5 * * * ?'),
  ('T-20', '失败×成功退款', '0 */5 * * * ?'),
  ('T-22', '支付结果补偿', '0 */5 * * * ?'),
  ('T-23', '合单子单收敛', '0 */5 * * * ?'),
  ('T-24', '回调重投', '0 */1 * * * ?'),
  ('T-25', '商户通知', '0 */1 * * * ?'),
  ('T-26', '短信推送', '0 */1 * * * ?'),
  ('T-27', '消息推送', '0 */1 * * * ?'),
  ('T-28', '指标巡检', '0 */5 * * * ?'),
  ('T-29', '阈值判定', '0 */5 * * * ?'),
  ('T-30', '告警升级', '0 */5 * * * ?'),
  ('T-31', '号源健康刷新', '0 */5 * * * ?'),
  ('T-32', '证书到期预警', '0 0 9 * * ?'),
  ('T-33', '租户欠费巡检', '0 0 8 * * ?'),
  ('T-34', '风险巡检', '0 0 3 * * ?'),
  ('T-35', '日切', '0 0 0 * * ?'),
  ('T-36', '归档', '0 30 4 * * ?'),
  ('T-37', '补归档', '0 0 5 * * ?'),
  ('T-38', '数据清理', '0 0 4 * * ?');

INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, CONCAT('MiliPay-', t.job_desc), NOW(), NOW(), 'SYSTEM', '',
    'CRON', t.cron, 'DO_NOTHING', 'FIRST', 'milipayJob',
    t.job_code, 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
FROM tmp_milipay_task_def t
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info i
                  WHERE i.executor_handler = 'milipayJob' AND i.executor_param = t.job_code);

DROP TEMPORARY TABLE `tmp_milipay_task_def`;

-- 9) S04/S07/S02 新增执行器的补注册（job_definition 已分别由 V102/V105/V106 登记）。
--    trigger_status 口径（见文件头）：非资金且执行器就绪 = 1；资金类 = 0 由运维启用。
-- 9.1 T-QUALIFICATION-EXPIRE 资质到期巡检（S04，MAINT/非资金，执行器 pay-merchant
--     MerchantQualificationExpireJobExecutor）→ 自动启用（trigger_status=1）。
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-资质到期巡检', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 0 3 * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-QUALIFICATION-EXPIRE', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-QUALIFICATION-EXPIRE');

-- 9.2 T-FREEZE-EXPIRE 冻结到期巡检（S07，FUND/资金类：动账解冻）→ 保持停止
--     （trigger_status=0），由运维复核后在控制台启用，避免未授权动账。
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-冻结到期巡检', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 40 3 * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-FREEZE-EXPIRE', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 0, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-FREEZE-EXPIRE');

-- 9.3 T-39 路由自动降级巡检（S02，ALERT/非资金，执行器 pay-route
--     RouteAutoDegradeJobExecutor）→ 自动启用（trigger_status=1）。
INSERT INTO xxl_job_info (job_group, job_desc, add_time, update_time, author, alarm_email,
    schedule_type, schedule_conf, misfire_strategy, executor_route_strategy, executor_handler,
    executor_param, executor_block_strategy, executor_timeout, executor_fail_retry_count,
    glue_type, glue_source, glue_remark, glue_updatetime, child_jobid, trigger_status,
    trigger_last_time, trigger_next_time)
SELECT @group_id, 'MiliPay-路由自动降级巡检', NOW(), NOW(), 'SYSTEM', '',
    'CRON', '0 */5 * * * ?', 'DO_NOTHING', 'FIRST', 'milipayJob',
    'T-39', 'SERIAL_EXECUTION', 0, 1,
    'BEAN', '', '', NOW(), '', 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_info WHERE executor_handler = 'milipayJob' AND executor_param = 'T-39');

-- 10) T-20 任务名/启用同步：V104 已把 job_definition 的任务名改为"失败×成功退款"，
--     注册行 job_desc 与状态一并对齐（T-20 有真实执行器 AbnormalRefundJobExecutor 且
--     非资金类（TRADE），按口径自动启用 trigger_status=1）。
UPDATE xxl_job_info
SET job_desc = 'MiliPay-失败×成功退款', update_time = NOW()
WHERE executor_handler = 'milipayJob' AND executor_param = 'T-20'
  AND job_desc <> 'MiliPay-失败×成功退款';

-- 11) 已有真实执行器的任务启用调度；占位任务保持停止（trigger_status=0），避免空跑。
--     补 T-20（V91 已启用 job_definition，xxl 侧此前漏启用，F04 收口）。
UPDATE xxl_job_info
SET trigger_status = 1, update_time = NOW()
WHERE executor_handler = 'milipayJob'
  AND executor_param IN ('T-18', 'T-19', 'T-20', 'T-22', 'T-31', 'T-32', 'T-21',
                         'T-LIFECYCLE', 'T-REFUND-QUERY');
