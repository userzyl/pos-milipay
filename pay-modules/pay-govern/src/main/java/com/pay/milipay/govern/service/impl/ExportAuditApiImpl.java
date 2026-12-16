package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.ExportAuditApi;
import com.pay.milipay.govern.repository.ExportAuditRepository;
import com.pay.milipay.govern.repository.model.ExportAuditPO;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 导出审计端口实现（B6c-R2）：平台库 export_audit（26 T-112）。
 * scope 记「类型:租户」，与 ExportTaskServiceImpl.writeAudit 保持同一口径。
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ExportAuditApiImpl implements ExportAuditApi {

    private final ExportAuditRepository auditMapper;

    public ExportAuditApiImpl(ExportAuditRepository auditMapper) {
        this.auditMapper = auditMapper;
    }

    @Override
    public void record(Entry entry) {
        ExportAuditPO po = new ExportAuditPO();
        po.auditNo = "EA" + UUID.randomUUID().toString().substring(0, 12);
        po.exportNo = entry.exportNo();
        po.operator = entry.operator() == null || entry.operator().isBlank()
                ? "SYSTEM" : entry.operator();
        po.clientIp = entry.clientIp();
        po.scope = entry.exportType() + ":" + (entry.tenantId() == null
                || entry.tenantId().isBlank() ? "ALL" : entry.tenantId());
        po.rowCnt = entry.rowCnt();
        // 失败原因列宽 128，超长截断避免审计本身写失败（与 B6a 失败审计同口径）。
        po.failReason = truncate(entry.failReason(), 128);
        po.createdAt = LocalDateTime.now();
        auditMapper.insert(po);
    }

    private static String truncate(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }
}
