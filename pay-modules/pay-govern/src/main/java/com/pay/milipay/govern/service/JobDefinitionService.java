package com.pay.milipay.govern.service;

import java.util.List;

/**
 * 任务定义 CRUD（§15.4.2 / B-08 / AUD-15）。
 *
 * <p>编辑边界（改代码前先读）：
 * <ul>
 *   <li>允许改 <b>cron / 超时 / 重试 / 告警组 / 启停 / 负责人</b>；</li>
 *   <li>不允许改 <b>任务编码</b>（全局唯一、创建后不可改）与 <b>分片维度</b>（改必须发版）；</li>
 *   <li><b>禁止物理删除</b>，只能 DISABLED；停用前校验"是否唯一承担该职责的任务"；</li>
 *   <li><b>资金类任务</b>新建/启用必须双人（提交人 ≠ 确认人），改 cron 须审批单号。</li>
 * </ul></p>
 */
public interface JobDefinitionService {

    /** 定义视图。 */
    record JobDefView(String jobCode, String jobName, String category, boolean financial,
                      String dimension, String cronExpr, int timeoutSeconds, int retryTimes,
                      int retryBackoffSeconds, String alarmGroup, String handbookUrl,
                      String owner, String status, String exclusiveDuty, String remark) {
    }

    /** 新建命令。 */
    record CreateCommand(String jobCode, String jobName, String category, Boolean financial,
                         String dimension, String cronExpr, Integer timeoutSeconds,
                         Integer retryTimes, Integer retryBackoffSeconds, String alarmGroup,
                         String handbookUrl, String owner, String remark,
                         String submitter, String confirmer) {
    }

    /** 编辑命令：只允许白名单字段。 */
    record EditCommand(String jobCode, String cronExpr, Integer timeoutSeconds,
                       Integer retryTimes, Integer retryBackoffSeconds, String alarmGroup,
                       String owner, String opNo, String submitter, String confirmer) {
    }

    List<JobDefView> list();

    JobDefView detail(String jobCode);

    /** 新建：编码唯一、处置手册必填、资金类双人。 */
    JobDefView create(CreateCommand command);

    /** 编辑：分片维度不在可改字段内（传了就忽略并判定为"需发版"）。 */
    JobDefView edit(EditCommand command);

    /** 停用：唯一承担职责的任务拒绝停用。 */
    JobDefView disable(String jobCode, String reason, String operator);

    /** 启用：资金类双人。 */
    JobDefView enable(String jobCode, String submitter, String confirmer);

    /** 复制：默认 DISABLED，避免复制即上线。 */
    JobDefView copy(String sourceJobCode, String newJobCode, String newJobName, String operator);
}
