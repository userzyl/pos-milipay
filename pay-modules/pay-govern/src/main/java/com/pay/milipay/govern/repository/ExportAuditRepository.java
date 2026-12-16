package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.BaseRepository;
import com.pay.milipay.govern.repository.model.ExportAuditPO;
import java.time.LocalDateTime;
import java.util.List;

public interface ExportAuditRepository extends BaseRepository<ExportAuditPO> {

    /** §15.6 日志中心 EXPORT 类检索（时间列 created_at；result 映射 fail_reason 是否为空）。 */
    List<ExportAuditPO> search(String operator, String keyword, String result,
                               LocalDateTime from, LocalDateTime to, int offset, int size);

    long searchCount(String operator, String keyword, String result,
                     LocalDateTime from, LocalDateTime to);

    /** 带租户谓词的检索（租户管理员只看自家；平台审计 tenantId 为空查全量）。 */
    List<ExportAuditPO> searchScoped(String tenantId, String operator, String keyword,
                                     String result, LocalDateTime from, LocalDateTime to,
                                     int offset, int size);

    long searchScopedCount(String tenantId, String operator, String keyword, String result,
                           LocalDateTime from, LocalDateTime to);
}
