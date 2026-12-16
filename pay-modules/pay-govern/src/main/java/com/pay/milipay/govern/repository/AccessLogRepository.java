package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.BaseRepository;
import com.pay.milipay.govern.repository.model.AccessLogPO;
import java.time.LocalDateTime;
import java.util.List;

/** access_log 仓储（§15.6 日志中心 ACCESS 类检索；只读）。 */
public interface AccessLogRepository extends BaseRepository<AccessLogPO> {

    List<AccessLogPO> search(String tenantId, String operator, String keyword, String result,
                             LocalDateTime from, LocalDateTime to, int offset, int size);

    long searchCount(String tenantId, String operator, String keyword, String result,
                     LocalDateTime from, LocalDateTime to);
}
