package com.pay.milipay.govern.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.LifecycleBusinessRepository;
import com.pay.milipay.govern.repository.LifecycleScopeRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 数据生命周期真实动作（P1-13 / 19 §9.1）。
 *
 * <p>归档：导出交易/退款/结算业务数据到归档 JSON，并登记 export_task + op_log。
 * 销毁：必须存在已通过的 DESTROY 审批单，按“导出→删除→销毁→出证明”四步执行：
 * 导出并计算 SHA-256 → 删除业务数据与 outbox → 覆写导出文件并删除 → destroy_record 记审批号与校验值。
 * 无审批直接拒绝，禁止 AUTO-LIFECYCLE 绕过。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class DataLifecycleActionServiceImpl implements DataLifecycleActionService {

    private final LifecycleBusinessRepository businessMapper;
    private final LifecycleScopeRepository scopeMapper;
    private final DataLifecycleGuardService guardService;
    private final ObjectMapper objectMapper;
    private final LogQueryService logQueryService;
    private final Path archiveDir;
    private final TransactionTemplate transactionTemplate;

    public DataLifecycleActionServiceImpl(LifecycleBusinessRepository businessMapper,
                                      LifecycleScopeRepository scopeMapper,
                                      DataLifecycleGuardService guardService,
                                      ObjectMapper objectMapper,
                                      LogQueryService logQueryService,
                                      @Value("${pay.lifecycle.archive-dir:logs/archive}") String archiveDir,
                                      TransactionTemplate transactionTemplate) {
        this.businessMapper = businessMapper;
        this.scopeMapper = scopeMapper;
        this.guardService = guardService;
        this.objectMapper = objectMapper;
        this.logQueryService = logQueryService;
        this.archiveDir = Path.of(archiveDir);
        this.transactionTemplate = transactionTemplate;
    }

    /** 归档：导出 pay_order/refund_order/settle_order 并留痕；不删除源数据。 */
    public int archive(String tenantId) {
        Export export = export(tenantId, "ARCHIVE");
        logQueryService.appendOpLog(tenantId, "SYSTEM", "LIFECYCLE", "ARCHIVE",
                export.fileRef, null, null, null);
        return export.rowCnt;
    }

    /** 清理：删除超过保留期的已投递/死信 outbox。 */
    public int cleanup(String tenantId) {
        return businessMapper.cleanupOutbox(tenantId, LocalDateTime.now().minusDays(180));
    }

    /** 销毁审批前置：无已通过 DESTROY 单直接拒绝。 */
    public void assertDestroyApproved(String tenantId) {
        if (businessMapper.findDestroyApproval(tenantId) == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "数据销毁缺少已通过的 DESTROY 审批单");
        }
    }

    /** 销毁四步；无审批直接拒绝。 */
    public int destroy(String tenantId) {
        // OPS-03 ②：服务层自身再做一次保全闸，防止绕过 Job 直接调用本服务。
        if (guardService != null) {
            guardService.assertDestroyAllowed(tenantId);
        }
        String approvalNo = businessMapper.findDestroyApproval(tenantId);
        if (approvalNo == null || approvalNo.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "数据销毁缺少已通过的 DESTROY 审批单");
        }
        // ① 导出 + SHA-256（事务外；失败不删数据）
        Export export = export(tenantId, "DESTROY");
        // ② + ④ 删除与证明同事务；失败整体回滚，导出文件保留，不会出现“数据已删、证明缺失”。
        Integer deleted = transactionTemplate.execute(status -> {
            int rows = deleteBusinessData(tenantId);
            scopeMapper.insertDestroyRecordWithProof("DR" + System.currentTimeMillis()
                            + UUID.randomUUID().toString().substring(0, 4),
                    "tenant:" + tenantId + ":runtime/outbox（主表与流水归档保留）",
                    rows, approvalNo, export.checksum);
            if (businessMapper.markApprovalExecuted(approvalNo) == 0) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "销毁审批状态推进失败（可能已执行）");
            }
            logQueryService.appendOpLog(tenantId, "SYSTEM", "LIFECYCLE", "DESTROY",
                    export.fileRef, null, null, null);
            return rows;
        });
        // ③ 事务提交后再销毁导出文件；失败时证明已落库，仅残留文件，可人工补偿。
        try {
            overwriteAndDelete(export.path);
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "销毁已完成但导出文件清理失败，请人工删除: " + export.fileRef);
        }
        return deleted == null ? 0 : deleted;
    }

    private int deleteBusinessData(String tenantId) {
        // OPS-03 拍板 A：交易/资金/对账主表及其流水/轨迹全部改为归档保留，不随租户注销物理删除。
        // 销毁只针对可清理的运行时附属数据（当前为已投递/死信 outbox）；在线 24 个月后转只读归档，
        // 结算/划付/对账/调账/日志按 5 年保留。
        return businessMapper.deleteOutbox(tenantId);
    }

    private Export export(String tenantId, String action) {
        List<Map<String, Object>> pay = businessMapper.selectPayOrders(tenantId);
        List<Map<String, Object>> refund = businessMapper.selectRefundOrders(tenantId);
        List<Map<String, Object>> settle = businessMapper.selectSettleOrders(tenantId);
        List<Map<String, Object>> payTrace = businessMapper.selectPayTraces(tenantId);
        List<Map<String, Object>> refundTrace = businessMapper.selectRefundTraces(tenantId);
        List<Map<String, Object>> flows = businessMapper.selectAccountFlows(tenantId);
        List<Map<String, Object>> vouchers = businessMapper.selectVouchers(tenantId);
        List<Map<String, Object>> entries = businessMapper.selectEntries(tenantId);
        List<Map<String, Object>> reconDetails = businessMapper.selectReconDetails(tenantId);
        List<Map<String, Object>> reconDiffs = businessMapper.selectReconDiffs(tenantId);
        List<Map<String, Object>> reconSummaries = businessMapper.selectReconSummaries(tenantId);
        List<Map<String, Object>> priceTax = businessMapper.selectPriceTaxChecks(tenantId);
        List<Map<String, Object>> payouts = businessMapper.selectPayouts(tenantId);
        List<Map<String, Object>> splits = businessMapper.selectSplitOrders(tenantId);
        List<Map<String, Object>> profits = businessMapper.selectProfitOrders(tenantId);
        List<Map<String, Object>> guarantees = businessMapper.selectGuaranteeFlows(tenantId);
        List<Map<String, Object>> adjusts = businessMapper.selectAdjustOrders(tenantId);
        List<Map<String, Object>> outbox = businessMapper.selectOutbox(tenantId);
        List<Map<String, Object>> attributions = businessMapper.selectAttributionSnapshots(tenantId);
        List<Map<String, Object>> abnormals = businessMapper.selectAbnormalOrders(tenantId);
        List<Map<String, Object>> disputes = businessMapper.selectDisputeCases(tenantId);
        List<Map<String, Object>> chargebacks = businessMapper.selectChargebackCases(tenantId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("action", action);
        payload.put("exportedAt", LocalDateTime.now().toString());
        payload.put("payOrders", pay);
        payload.put("refundOrders", refund);
        payload.put("settleOrders", settle);
        payload.put("payTraces", payTrace);
        payload.put("refundTraces", refundTrace);
        payload.put("accountFlows", flows);
        payload.put("vouchers", vouchers);
        payload.put("entries", entries);
        payload.put("reconDetails", reconDetails);
        payload.put("reconDiffs", reconDiffs);
        payload.put("reconSummaries", reconSummaries);
        payload.put("priceTaxChecks", priceTax);
        payload.put("payouts", payouts);
        payload.put("splitOrders", splits);
        payload.put("profitOrders", profits);
        payload.put("guaranteeFlows", guarantees);
        payload.put("adjustOrders", adjusts);
        payload.put("outboxMessages", outbox);
        payload.put("attributionSnapshots", attributions);
        payload.put("abnormalOrders", abnormals);
        payload.put("disputeCases", disputes);
        payload.put("chargebackCases", chargebacks);
        try {
            Files.createDirectories(archiveDir);
            String fileName = tenantId + "-" + action + "-" + System.currentTimeMillis() + ".json";
            Path path = archiveDir.resolve(fileName);
            byte[] bytes = objectMapper.writeValueAsBytes(payload);
            Files.write(path, bytes);
            String checksum = sha256(bytes);
            int rows = pay.size() + refund.size() + settle.size() + payTrace.size()
                    + refundTrace.size() + flows.size() + vouchers.size() + entries.size()
                    + reconDetails.size() + reconDiffs.size() + reconSummaries.size()
                    + priceTax.size() + payouts.size() + splits.size() + profits.size()
                    + guarantees.size() + adjusts.size() + outbox.size() + attributions.size()
                    + abnormals.size() + disputes.size() + chargebacks.size();
            String exportNo = "EX" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().substring(0, 4);
            businessMapper.insertExportTask(exportNo, tenantId, rows, fileName);
            return new Export(fileName, path, rows, checksum);
        } catch (Exception e) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "生命周期导出失败: " + e.getMessage());
        }
    }

    private void overwriteAndDelete(Path path) {
        try {
            long size = Files.size(path);
            Files.write(path, new byte[(int) Math.min(size, Integer.MAX_VALUE)]);
            Files.delete(path);
        } catch (Exception e) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "销毁导出文件失败: " + e.getMessage());
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private record Export(String fileRef, Path path, int rowCnt, String checksum) {
    }
}
