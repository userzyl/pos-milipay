package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.LifecycleBusinessRepository;
import com.pay.milipay.govern.mapper.LifecycleBusinessMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LifecycleBusinessRepositoryImpl implements LifecycleBusinessRepository {

    private final LifecycleBusinessMapper mapper;

    public LifecycleBusinessRepositoryImpl(LifecycleBusinessMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<Map<String, Object>> selectPayOrders(String tenantId) {
        return mapper.selectPayOrders(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectRefundOrders(String tenantId) {
        return mapper.selectRefundOrders(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectSettleOrders(String tenantId) {
        return mapper.selectSettleOrders(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectPayTraces(String tenantId) {
        return mapper.selectPayTraces(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectRefundTraces(String tenantId) {
        return mapper.selectRefundTraces(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectAccountFlows(String tenantId) {
        return mapper.selectAccountFlows(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectVouchers(String tenantId) {
        return mapper.selectVouchers(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectEntries(String tenantId) {
        return mapper.selectEntries(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectOutbox(String tenantId) {
        return mapper.selectOutbox(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectAttributionSnapshots(String tenantId) {
        return mapper.selectAttributionSnapshots(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectAbnormalOrders(String tenantId) {
        return mapper.selectAbnormalOrders(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectDisputeCases(String tenantId) {
        return mapper.selectDisputeCases(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectChargebackCases(String tenantId) {
        return mapper.selectChargebackCases(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectPayouts(String tenantId) {
        return mapper.selectPayouts(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectSplitOrders(String tenantId) {
        return mapper.selectSplitOrders(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectProfitOrders(String tenantId) {
        return mapper.selectProfitOrders(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectGuaranteeFlows(String tenantId) {
        return mapper.selectGuaranteeFlows(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectAdjustOrders(String tenantId) {
        return mapper.selectAdjustOrders(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectReconDetails(String tenantId) {
        return mapper.selectReconDetails(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectReconDiffs(String tenantId) {
        return mapper.selectReconDiffs(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectReconSummaries(String tenantId) {
        return mapper.selectReconSummaries(tenantId);
    }

    @Override
    public List<Map<String, Object>> selectPriceTaxChecks(String tenantId) {
        return mapper.selectPriceTaxChecks(tenantId);
    }

    @Override
    public int markApprovalExecuted(String approvalNo) {
        return mapper.markApprovalExecuted(approvalNo);
    }

    @Override
    public String findDestroyApproval(String tenantId) {
        return mapper.findDestroyApproval(tenantId);
    }

    @Override
    public int insertExportTask(String exportNo, String tenantId, int rowCnt, String fileRef) {
        return mapper.insertExportTask(exportNo, tenantId, rowCnt, fileRef);
    }

    @Override
    public int deleteOutbox(String tenantId) {
        return mapper.deleteOutbox(tenantId);
    }

    @Override
    public int cleanupOutbox(String tenantId, LocalDateTime before) {
        return mapper.cleanupOutbox(tenantId, before);
    }
}
