package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.entity.DispositionRecordPO;
import com.pay.milipay.risk.tenantmapper.DispositionRecordMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 限制新增/限制处置记录（26 T-126，01/19 §4）。
 *
 * <p>处置只增不改：本服务不提供更新/删除入口，到期失效由期限 deadline 与后续处置单叠加表达。
 * 处置人、理由、期限三必填，缺一无法解释“为什么限制、限制到何时”。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class DispositionService {

    private static final Set<String> SCOPES = Set.of("MERCHANT", "SOURCE", "APP");

    private final DispositionRecordMapper dispositionMapper;

    public DispositionService(DispositionRecordMapper dispositionMapper) {
        this.dispositionMapper = dispositionMapper;
    }

    public record CreateCommand(String tenantId, String mchNo, String operator, String reason,
                                LocalDateTime deadline, String scope, String scopeValue) {
    }

    /**
     * 追加一条处置记录。
     *
     * @param command 处置命令
     * @return 新记录
     */
    public DispositionRecordPO create(CreateCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.operator()) || isBlank(command.reason()) || command.deadline() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "处置人、理由、期限与商户为必填");
        }
        String scope = command.scope() == null ? "MERCHANT" : command.scope().trim().toUpperCase();
        if (!SCOPES.contains(scope)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "处置范围必须是 MERCHANT/SOURCE/APP");
        }
        String scopeValue = isBlank(command.scopeValue()) ? command.mchNo() : command.scopeValue();
        DispositionRecordPO po = new DispositionRecordPO();
        po.dispositionNo = "DP" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.operator = command.operator();
        po.reason = truncate(command.reason(), 256);
        po.deadline = command.deadline();
        po.scope = scope;
        po.scopeValue = scopeValue;
        dispositionMapper.insert(po);
        return po;
    }

    public List<DispositionRecordPO> list(String tenantId, String mchNo) {
        QueryWrapper<DispositionRecordPO> query = new QueryWrapper<DispositionRecordPO>()
                .orderByDesc("created_at");
        if (!isBlank(tenantId)) {
            query.eq("tenant_id", tenantId);
        }
        if (!isBlank(mchNo)) {
            query.eq("mch_no", mchNo);
        }
        return dispositionMapper.selectList(query);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
