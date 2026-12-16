package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 生命周期业务数据读写（P1-13 / 19 §9.1）：归档导出与销毁删除。 */
@Mapper
public interface LifecycleBusinessMapper {

    
    List<Map<String, Object>> selectPayOrders(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectRefundOrders(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectSettleOrders(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectPayTraces(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectRefundTraces(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectAccountFlows(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectVouchers(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectEntries(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectOutbox(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectAttributionSnapshots(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectAbnormalOrders(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectDisputeCases(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectChargebackCases(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectPayouts(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectSplitOrders(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectProfitOrders(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectGuaranteeFlows(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectAdjustOrders(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectReconDetails(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectReconDiffs(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectReconSummaries(@Param("tenantId") String tenantId);

    
    List<Map<String, Object>> selectPriceTaxChecks(@Param("tenantId") String tenantId);

    
    int markApprovalExecuted(@Param("approvalNo") String approvalNo);

    /** 销毁审批：审批中心 DESTROY 单且已通过；无审批不得销毁（19 §9.1）。 */
    
    String findDestroyApproval(@Param("tenantId") String tenantId);

    
    int insertExportTask(@Param("exportNo") String exportNo,
                         @Param("tenantId") String tenantId,
                         @Param("rowCnt") int rowCnt,
                         @Param("fileRef") String fileRef);

    
    int deleteOutbox(@Param("tenantId") String tenantId);

    
    int cleanupOutbox(@Param("tenantId") String tenantId,
                      @Param("before") LocalDateTime before);
}
