-- V104（F04 / 37 号报告 §5 M07/F04-3：调度三处对齐）
--
-- ① T-20 任务名对齐：V53 登记名"异常池推进"已过时。执行器（AbnormalRefundJobExecutor）
--    的实际职责是消费 abnormal.refund.required 事件，对"失败×成功"异常单先补记渠道
--    入账再退款；V91 已把 remark 对齐为"F04 失败×成功退款（先补记渠道入账再退款）"，
--    但 job_name 未同步。本迁移把 job_name 一并改为"失败×成功退款"。
--
-- ② T-19 / T-20 / T-22 cron 三处对齐核对结论（无 DDL，仅留档）：
--    - job_definition（V53）：T-19 / T-20 / T-22 均为 '0 */5 * * * ?'；
--    - xxl-job 注册脚本（deploy/docker/xxl-job/register-milipay-jobs.sql）：三者均为 '0 */5 * * * ?'；
--    - 执行器节奏：T-19 closeExpired 即时扫描过期单、T-20 outbox.pending(100) 批处理、
--      T-22 queryPending(now-5min) 均按 5 分钟节拍设计。
--    三处一致，以执行器实际节奏为准无需变更，本迁移不改 cron。
--
-- ③ T-QUALIFICATION-EXPIRE / T-FREEZE-EXPIRE / T-39 的 job_definition 行已分别由
--    V102 / V105 / V106 登记，本迁移不改；其 xxl-job 注册行在
--    deploy/docker/xxl-job/register-milipay-jobs.sql 同步补齐（trigger_status 口径：
--    有执行器且非资金 = 1，资金类 = 0 由运维启用，逐行注释见该脚本）。
--
-- 回滚：
--   UPDATE job_definition SET job_name='异常池推进' WHERE job_code='T-20';

UPDATE `job_definition`
   SET `job_name` = '失败×成功退款',
       `remark` = 'F04 失败×成功退款（先补记渠道入账再退款）'
 WHERE `job_code` = 'T-20';
