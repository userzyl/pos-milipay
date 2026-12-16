-- V67（P0-13 / §15.4.1 L3243）：无执行器的登记任务置 DISABLED。
--
-- 口径：登记 40 项
--   - 已有执行器 8 项：T-18 / T-19 / T-21 / T-22 / T-31 / T-32 / T-LIFECYCLE / T-REFUND-QUERY
--     （T-PAY-QUERY 已对齐为登记码 T-22；其余 3 个孤儿码不在登记表，见结果清单）
--   - 剩余 32 项无执行器，全部置 DISABLED，避免占位执行器每轮返回 NOT_IMPLEMENTED + FAILED。
--
-- 只改 status，不物理删除（§15.4.2）；重复执行影响 0 行。

UPDATE `job_definition`
   SET `status` = 'DISABLED',
       `remark` = CONCAT(COALESCE(`remark`, ''), ' [V67:无执行器]')
 WHERE `status` = 'ENABLED'
   AND `job_code` IN (
     'T-01','T-02','T-03','T-04','T-05','T-06','T-07','T-08','T-09','T-10',
     'T-11','T-12','T-13','T-14','T-15','T-16','T-17','T-20',
     'T-23','T-24','T-25','T-26','T-27','T-28','T-29','T-30',
     'T-33','T-34','T-35','T-36','T-37','T-38'
   );
