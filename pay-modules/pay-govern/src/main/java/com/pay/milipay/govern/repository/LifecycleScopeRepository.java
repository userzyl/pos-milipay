package com.pay.milipay.govern.repository;

import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface LifecycleScopeRepository {

    List<String> findAccountNos(@Param("tenantId") String tenantId);
    int cleanupOutbox(@Param("tenantId") String tenantId, @Param("before") java.time.LocalDateTime before);
    int destroyOutbox(@Param("tenantId") String tenantId);
    int insertDestroyRecordWithProof(@Param("destroyNo") String destroyNo, @Param("dataScope") String dataScope, @Param("rowCnt") int rowCnt, @Param("approvalNo") String approvalNo, @Param("verifyRef") String verifyRef);
}
