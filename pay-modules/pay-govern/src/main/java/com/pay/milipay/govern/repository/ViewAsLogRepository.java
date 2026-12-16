package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.BaseRepository;
import com.pay.milipay.govern.repository.model.ViewAsLogPO;
import java.time.LocalDateTime;
import java.util.List;

/** view_as_log 仓储（§15.6 日志中心 VIEW_AS 类检索；只读）。 */
public interface ViewAsLogRepository extends BaseRepository<ViewAsLogPO> {

    List<ViewAsLogPO> search(String tenantId, String operator, String keyword, String result,
                             LocalDateTime from, LocalDateTime to, int offset, int size);

    long searchCount(String tenantId, String operator, String keyword, String result,
                     LocalDateTime from, LocalDateTime to);
}
