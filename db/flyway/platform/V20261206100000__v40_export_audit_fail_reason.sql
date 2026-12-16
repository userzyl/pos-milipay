-- V40：B6A-P3-3 失败导出审计。T-112 要求导出行为留痕；失败任务此前只改 export_task.status，
-- export_audit 无记录。新增失败原因列，成功导出为空，失败导出 row_cnt 为空 + fail_reason。
ALTER TABLE `export_audit`
  ADD COLUMN `fail_reason` VARCHAR(128) NULL DEFAULT NULL COMMENT '失败原因（成功为空）' AFTER `row_cnt`;
