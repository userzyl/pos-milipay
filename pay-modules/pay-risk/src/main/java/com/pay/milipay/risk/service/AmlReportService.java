package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.entity.AmlReportPO;
import com.pay.milipay.risk.mapper.AmlReportMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * AML 可疑/大额交易报送（01/19 §5.4，26 T-89）。
 *
 * <p>报送流水号幂等：同一 report_no 重复提交不再入库，返回已有记录并标记 created=false，
 * 避免监管系统把重复报送判为异常。报送记录不可修改，状态回执另走 ACK/RETURNED 更新。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class AmlReportService {

    private static final Set<String> TYPES = Set.of("SUSPICIOUS", "LARGE", "CROSS_BORDER");

    private final AmlReportMapper reportMapper;

    public AmlReportService(AmlReportMapper reportMapper) {
        this.reportMapper = reportMapper;
    }

    public record SubmitCommand(String reportNo, String tenantId, String mchNo, String reportType,
                                Long amountFen, String txRefs, String receiver,
                                LocalDateTime submittedAt) {
    }

    /** created=false 表示命中幂等，已有同号报送未重复入库。 */
    public record SubmitResult(AmlReportPO report, boolean created) {
    }

    /**
     * 提交报送。
     *
     * @param command 报送命令
     * @return 报送记录与是否新建
     */
    public SubmitResult submit(SubmitCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String type = upper(command.reportType());
        if (type == null || !TYPES.contains(type)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "报送类型必须是 SUSPICIOUS/LARGE/CROSS_BORDER");
        }
        if (command.amountFen() != null && command.amountFen() < 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        String reportNo = isBlank(command.reportNo())
                ? "AR" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4)
                : command.reportNo().trim();
        AmlReportPO existing = reportMapper.selectOne(new QueryWrapper<AmlReportPO>()
                .eq("report_no", reportNo).last("LIMIT 1"));
        if (existing != null) {
            return new SubmitResult(existing, false);
        }
        AmlReportPO po = new AmlReportPO();
        po.reportNo = reportNo;
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.reportType = type;
        po.amount = command.amountFen();
        po.txRefs = command.txRefs();
        po.receiver = command.receiver();
        po.submittedAt = command.submittedAt() == null ? LocalDateTime.now() : command.submittedAt();
        po.status = "SUBMITTED";
        reportMapper.insert(po);
        return new SubmitResult(po, true);
    }

    public List<AmlReportPO> list(String tenantId, String status) {
        QueryWrapper<AmlReportPO> query = new QueryWrapper<AmlReportPO>().orderByDesc("submitted_at");
        if (!isBlank(tenantId)) {
            query.eq("tenant_id", tenantId);
        }
        if (!isBlank(status)) {
            query.eq("status", upper(status));
        }
        return reportMapper.selectList(query);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }
}
