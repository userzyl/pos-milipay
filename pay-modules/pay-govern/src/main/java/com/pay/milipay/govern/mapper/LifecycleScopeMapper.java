package com.pay.milipay.govern.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 生命周期作用域与动作（P0-1 / P1-13）：账户范围、清理与销毁记录。 */
@Mapper
public interface LifecycleScopeMapper {

    
    List<String> findAccountNos(@Param("tenantId") String tenantId);

    /** 清理：删除已投递/死信且超过保留期的 outbox 消息（真实删除动作）。 */
    
    int cleanupOutbox(@Param("tenantId") String tenantId,
                      @Param("before") java.time.LocalDateTime before);

    /** 销毁：覆盖/物理删除租户 outbox（真实销毁动作，仅生命周期到期任务调用）。 */
    
    int destroyOutbox(@Param("tenantId") String tenantId);

    /** 销毁审批执行记录：写 destroy_record（与业务删除同事务）。 */
    int insertDestroyRecordWithProof(@Param("destroyNo") String destroyNo,
                                     @Param("dataScope") String dataScope,
                                     @Param("rowCnt") int rowCnt,
                                     @Param("approvalNo") String approvalNo,
                                     @Param("verifyRef") String verifyRef);
}
