package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.JobRecordPO;
import java.time.LocalDateTime;

public interface JobService {

    /** 手工触发（默认 MANUAL）；调度触发请用 4 参重载显式传 SCHEDULED。 */
    public JobRecordPO start(String jobCode, String operator, Integer shardNo);

    /** S09：start 支持触发方式（trigger_type：MANUAL / SCHEDULED，写入 job_record）。 */
    public JobRecordPO start(String jobCode, String operator, Integer shardNo, String triggerType);

    public JobRecordPO finish(String jobNo, String status, int total, int fail, int costMs);

    /** S09：finish 支持失败原因落库（fail_reason，成功为空）。 */
    public JobRecordPO finish(String jobNo, String status, int total, int fail, int costMs,
                              String failReason);

    public JobRecordPO rerun(String jobNo, String operator, String approver, String reason);

    public JobRecordPO require(String jobNo);

    /** S09：执行记录分页（page/page_size，默认 20、上限 200）；支持 trigger_type 与时间范围筛选。 */
    public com.pay.milipay.common.api.PageResult<com.pay.milipay.govern.controller.dto.JobRecordVo> records(String jobCode,
                                                                      String status, String triggerType,
                                                                      LocalDateTime from, LocalDateTime to,
                                                                      int page, int pageSize);

    /** M07：资金类任务禁止手工结束；非资金类只能落 FAILED/ABORTED。 */
    public void assertManualFinishAllowed(String jobNo, String status);
}
