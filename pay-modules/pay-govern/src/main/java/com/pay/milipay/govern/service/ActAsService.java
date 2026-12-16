package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.ActAsApi;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** §15.2 代操作：申请 → 双人复核 → 进入/退出审计。 */
public interface ActAsService extends ActAsApi {

    record ApplyCommand(String applicantId, String applicantTenantId, String targetTenantId,
                        String reason, String scopeJson, LocalDateTime startAt,
                        LocalDateTime expireAt) {
    }

    /** 发起代操作申请（PENDING）。 */
    Map<String, Object> apply(ApplyCommand command);

    /** 审批：第一人记录 approver1，第二人（不同人）通过后 ACTIVE 并生成审批单号。 */
    Map<String, Object> approve(String requestNo, String approver);

    Map<String, Object> reject(String requestNo, String approver);

    /** 列表（按申请人/被代理租户/状态）。 */
    record Page(List<Map<String, Object>> list, long total, boolean hasMore) {
    }

    Page list(String applicantId, String targetTenantId, String status, int page, int size);
}
