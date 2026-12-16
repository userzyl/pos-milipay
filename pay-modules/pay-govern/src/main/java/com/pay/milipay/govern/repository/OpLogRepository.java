package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.model.OpLogPO;
import java.time.LocalDateTime;
import java.util.List;

/**
 * op_log 仓储接口。**刻意不继承 BaseRepository 的写方法**（update/delete）：
 * 操作日志只增不改不删（§15.6.4），把"改不了"做在类型层面而不是靠 code review。
 */
public interface OpLogRepository {

    int insert(OpLogPO po);

    /** 统一检索（时间区间必填）。 */
    List<OpLogPO> search(String tenantId, String operator, String module, String action,
                         String keyword, LocalDateTime from, LocalDateTime to,
                         int offset, int limit);

    long searchCount(String tenantId, String operator, String module, String action,
                     String keyword, LocalDateTime from, LocalDateTime to);

    /** FUND_OP：资金操作日志（结算/划付/分账/分润/调账）。 */
    List<OpLogPO> searchFund(String tenantId, String operator, String module, String action,
                             String keyword, LocalDateTime from, LocalDateTime to,
                             int offset, int limit);

    long searchFundCount(String tenantId, String operator, String module, String action,
                         String keyword, LocalDateTime from, LocalDateTime to);

    /** 详情；tenantId 非空时强制租户谓词。 */
    OpLogPO findByIdScoped(Long id, String tenantId);

    List<OpLogPO> byTraceId(String traceId);

    OpLogPO lastChainEntry(String tenantId);

    List<OpLogPO> chainSegment(String tenantId, long fromLogNo, int limit);
}
