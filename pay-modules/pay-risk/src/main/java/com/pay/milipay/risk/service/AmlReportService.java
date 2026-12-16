package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.AmlReportPO;
import java.time.LocalDateTime;
import java.util.List;

public interface AmlReportService {

    public record SubmitCommand(String reportNo, String tenantId, String mchNo, String reportType,
                                Long amountFen, String txRefs, String receiver,
                                LocalDateTime submittedAt) {
    }
    /** created=false 表示命中幂等，已有同号报送未重复入库。 */
    public record SubmitResult(AmlReportPO report, boolean created) {
    }
    public SubmitResult submit(SubmitCommand command);
    public List<AmlReportPO> list(String tenantId, String status);
}
