package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * §15.2 代操作申请/审批（act_as_request）与审计（act_as_log 由仓储写入）。
 *
 * <p>双人复核：approver1 / approver2 必须是两个不同自然人，且都不得是申请人。</p>
 */
@Mapper
public interface ActAsRequestMapper {

    int insertRequest(@Param("requestNo") String requestNo,
                      @Param("applicantId") String applicantId,
                      @Param("applicantTenantId") String applicantTenantId,
                      @Param("targetTenantId") String targetTenantId,
                      @Param("reason") String reason,
                      @Param("scopeJson") String scopeJson,
                      @Param("requestedStartAt") LocalDateTime requestedStartAt,
                      @Param("requestedExpireAt") LocalDateTime requestedExpireAt);

    Map<String, Object> findRequest(@Param("requestNo") String requestNo);

    Map<String, Object> findByApprovalNo(@Param("approvalNo") String approvalNo);

    /** 第一个审批人：PENDING → APPROVING。 */
    int approveFirst(@Param("requestNo") String requestNo, @Param("approver") String approver,
                     @Param("now") LocalDateTime now);

    /** 第二个审批人：APPROVING → ACTIVE；两人必须不同。 */
    int approveSecond(@Param("requestNo") String requestNo, @Param("approver") String approver,
                      @Param("now") LocalDateTime now);

    int reject(@Param("requestNo") String requestNo, @Param("approver") String approver,
               @Param("now") LocalDateTime now);

    int expire(@Param("requestNo") String requestNo, @Param("now") LocalDateTime now);

    List<Map<String, Object>> list(@Param("applicantId") String applicantId,
                                   @Param("targetTenantId") String targetTenantId,
                                   @Param("status") String status,
                                   @Param("offset") int offset,
                                   @Param("limit") int limit);

    long count(@Param("applicantId") String applicantId,
               @Param("targetTenantId") String targetTenantId,
               @Param("status") String status);
}
