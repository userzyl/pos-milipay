package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.BaseRepository;
import com.pay.milipay.govern.repository.model.SecurityEventLogPO;
import java.time.LocalDateTime;
import java.util.List;

/** security_event_log 仓储（V103 / S09；§15.6 日志中心 SECURITY 类检索）。 */
public interface SecurityEventLogRepository extends BaseRepository<SecurityEventLogPO> {

    List<SecurityEventLogPO> search(String tenantId, String operator, String keyword, String result,
                                    LocalDateTime from, LocalDateTime to, int offset, int size);

    long searchCount(String tenantId, String operator, String keyword, String result,
                     LocalDateTime from, LocalDateTime to);
}
