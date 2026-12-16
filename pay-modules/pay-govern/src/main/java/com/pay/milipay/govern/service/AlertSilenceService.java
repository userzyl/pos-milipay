package com.pay.milipay.govern.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** §15.5 告警静默：有时限、有审批人，过期自动恢复；无审批人不得上线静默。 */
public interface AlertSilenceService {

    record CreateCommand(String ruleCode, String reason, String approver,
                         LocalDateTime startAt, LocalDateTime endAt, String operator) {
    }

    Map<String, Object> create(CreateCommand command);

    Map<String, Object> revoke(String silenceNo, String operator);

    List<Map<String, Object>> list(String ruleCode, String status, int page, int size);

    /** 告警发送前判断：命中生效中的静默则只记不通知。 */
    boolean isSilenced(String ruleCode, LocalDateTime now);

    /** 定时任务调用：把到期静默置为 EXPIRED（自动恢复通知）。 */
    int expireDue(LocalDateTime now);
}
